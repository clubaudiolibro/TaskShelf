package it.clubaudiolibro.taskshelf.widget

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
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
import androidx.glance.layout.RowScope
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
import it.clubaudiolibro.taskshelf.ui.components.ListIcons
import it.clubaudiolibro.taskshelf.ui.screens.viewIcon
import it.clubaudiolibro.taskshelf.ui.theme.DayColors
import it.clubaudiolibro.taskshelf.ui.theme.NightColors
import it.clubaudiolibro.taskshelf.ui.theme.ShelfColors
import java.time.LocalDate

/** L'elenco sulla Home: barra con la lista e i comandi, sotto le attività da spuntare. */
class TaskWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(180.dp, 110.dp), DpSize(WIDE, 110.dp)))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = Store.get(context)
        val first = store.load()
        val prefs = WidgetPrefs(context)
        val widget = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            val changes = remember { store.observe() }
            val data by changes.collectAsState(first)
            val version by WidgetPrefs.changes.collectAsState()
            val choosing by WidgetPrefs.choosing.collectAsState()
            val shown = remember(version) { prefs.view(widget) to prefs.backdrop(widget) }
            WidgetContent(context, data, widget, shown.first, shown.second, widget in choosing, LocalDate.now())
        }
    }

    companion object {
        suspend fun refresh(context: Context) = TaskWidget().updateAll(context)
    }
}

/** Da questa larghezza nella barra ci stanno tutti i comandi. */
private val WIDE = 300.dp

private fun both(pick: (ShelfColors) -> Color): ColorProvider = ColorProvider(pick(DayColors), pick(NightColors))

private fun tint(index: Int) = both { it.tints[index.mod(it.tints.size)] }

private fun text(size: Int, color: ColorProvider, bold: Boolean = true) =
    TextStyle(color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)

/** Una vista o una lista con la sua icona e la sua tinta. */
private class Face(val icon: ImageVector, val tint: ColorProvider)

private fun face(data: Dataset, view: String): Face {
    val list = data.list(Views.listId(view)) ?: return Face(viewIcon(view), both { it.accent })
    return Face(ListIcons.of(list.icon), tint(list.color))
}

/** Le viste e poi le liste, nell'ordine della schermata Liste. */
private fun choices(data: Dataset): List<String> {
    val folders = data.folders.map { it.id }
    val lists = data.lists.filter { it.folderId !in folders } + folders.flatMap { id -> data.lists.filter { it.folderId == id } }
    return listOf(Views.MY_DAY, Views.STARRED, Views.PLANNED, Views.ALL) + lists.map { Views.list(it.id) }
}

private fun entries(data: Dataset, view: String, today: LocalDate): List<DayEntry> =
    if (view == Views.MY_DAY) Views.day(data, today, today).filter { !it.task.done } else Views.open(data, view, today).map { DayEntry(it, null) }

@Composable
fun WidgetContent(context: Context, data: Dataset, widget: Int, view: String, backdrop: Backdrop, choosing: Boolean, today: LocalDate) {
    // la lista scelta può essere stata eliminata
    val shown = if (Views.exists(data, view)) view else Views.MY_DAY
    WidgetFrame(context, data, widget, shown, backdrop, choosing) {
        if (choosing) {
            LazyColumn(GlanceModifier.fillMaxSize()) {
                items(choices(data), { it.hashCode().toLong() }) { ChoiceRow(context, data, it, it == shown, today) }
            }
        } else {
            val found = entries(data, shown, today)
            if (found.isEmpty()) {
                Box(GlanceModifier.fillMaxSize().clickable(actionStartActivity(MainActivity.openView(context, shown))), contentAlignment = Alignment.Center) {
                    Text(if (shown == Views.MY_DAY) "Niente per oggi" else "Niente da fare qui", style = text(16, both { it.page.ink }))
                }
            } else LazyColumn(GlanceModifier.fillMaxSize()) {
                items(found.take(60), { it.task.id.hashCode().toLong() }) { WidgetRow(context, data, it, shown == Views.MY_DAY, today) }
            }
        }
    }
}

/** Lo sfondo e la barra; [body] è quello che ci sta sotto. */
@Composable
internal fun WidgetFrame(context: Context, data: Dataset, widget: Int, view: String, backdrop: Backdrop, choosing: Boolean, body: @Composable () -> Unit) {
    val wide = LocalSize.current.width >= WIDE
    val face = face(data, view)
    val ink = both { it.page.ink }
    val accent = both { it.accent }
    Column(GlanceModifier.fillMaxSize().appWidgetBackground().background(both { it.soft.copy(alpha = backdrop.alpha) }).cornerRadius(28.dp)) {
        Row(
            GlanceModifier.fillMaxWidth().height(56.dp).background(both { it.page.back.copy(alpha = if (backdrop == Backdrop.SOLID) 1f else 0.85f) }).padding(start = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (wide) Box(
                GlanceModifier.size(width = 40.dp, height = 48.dp).semantics { contentDescription = "Apri TaskShelf" }.clickable(actionStartActivity(MainActivity.openView(context, view))),
                contentAlignment = Alignment.Center,
            ) { Image(ImageProvider(R.mipmap.ic_launcher), null, GlanceModifier.size(28.dp)) }
            Row(
                GlanceModifier.defaultWeight().height(48.dp).padding(start = 6.dp).semantics { contentDescription = "Cambia lista, ora ${Views.title(data, view)}" }
                    .clickable(actionRunCallback<ChooserAction>(actionParametersOf(OPEN to !choosing))),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(WidgetIcons.of(context, face.icon), null, GlanceModifier.size(22.dp), colorFilter = ColorFilter.tint(face.tint))
                // il nome lungo si accorcia e la freccia resta sempre visibile
                Text(Views.title(data, view), GlanceModifier.defaultWeight().padding(start = 8.dp), style = text(17, ink), maxLines = 1)
                Image(WidgetIcons.of(context, if (choosing) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore), null, GlanceModifier.size(24.dp), colorFilter = ColorFilter.tint(ink))
            }
            if (wide) BarButton(context, Icons.Rounded.Refresh, "Aggiorna", accent, actionRunCallback<RefreshAction>())
            BarButton(context, Icons.Rounded.Add, "Aggiungi un'attività", accent, actionStartActivity(QuickAddActivity.intent(context, view)))
            if (wide) BarButton(context, Icons.Outlined.Settings, "Impostazioni del widget", accent, actionStartActivity(WidgetConfigActivity.intent(context, widget)))
        }
        Box(GlanceModifier.fillMaxWidth().defaultWeight().padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)) { body() }
    }
}

@Composable
private fun BarButton(context: Context, icon: ImageVector, label: String, tint: ColorProvider, action: Action) {
    Box(GlanceModifier.size(width = 38.dp, height = 48.dp).semantics { contentDescription = label }.clickable(action), contentAlignment = Alignment.Center) {
        Image(WidgetIcons.of(context, icon), null, GlanceModifier.size(24.dp), colorFilter = ColorFilter.tint(tint))
    }
}

/** Una scheda staccata dalla successiva. */
@Composable
private fun Card(back: ColorProvider, modifier: GlanceModifier = GlanceModifier, content: @Composable RowScope.() -> Unit) {
    Box(GlanceModifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Row(modifier.fillMaxWidth().background(back).cornerRadius(14.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

@Composable
internal fun ChoiceRow(context: Context, data: Dataset, view: String, current: Boolean, today: LocalDate) {
    val face = face(data, view)
    val muted = both { it.page.muted }
    Card(both { it.page.back }, GlanceModifier.clickable(actionRunCallback<ChooseAction>(actionParametersOf(VIEW to view)))) {
        Box(GlanceModifier.size(44.dp), contentAlignment = Alignment.Center) {
            Image(WidgetIcons.of(context, face.icon), null, GlanceModifier.size(24.dp), colorFilter = ColorFilter.tint(face.tint))
        }
        Column(GlanceModifier.defaultWeight().padding(vertical = 10.dp)) {
            Text(Views.title(data, view), style = text(16, both { it.page.ink }), maxLines = 1)
            val folder = data.list(Views.listId(view))?.folderId?.let { id -> data.folders.find { it.id == id } }
            if (folder != null) Text(folder.name, style = text(13, muted, bold = false), maxLines = 1)
        }
        val count = entries(data, view, today).size
        if (count > 0) Text("$count", GlanceModifier.padding(horizontal = 8.dp), style = text(14, muted))
        if (current) Image(WidgetIcons.of(context, Icons.Rounded.Check), "Scelta", GlanceModifier.size(24.dp), colorFilter = ColorFilter.tint(both { it.accent }))
        Box(GlanceModifier.width(8.dp)) { }
    }
}

@Composable
internal fun WidgetRow(context: Context, data: Dataset, entry: DayEntry, day: Boolean, today: LocalDate) {
    val task = entry.task
    val target = actionParametersOf(TASK to task.id)
    val ink = both { it.of(entry.part).ink }
    val muted = both { it.of(entry.part).muted }
    // sulle schede bianche cerchio e stella prendono la tinta della lista
    val mark = if (entry.part == null) tint(data.list(task.listId)?.color ?: 0) else ink
    Card(both { it.of(entry.part).back }) {
        Icon(R.drawable.ic_circle, "Completa ${task.title}", mark, GlanceModifier.clickable(actionRunCallback<CompleteAction>(target)))
        Column(GlanceModifier.defaultWeight().padding(vertical = 10.dp).clickable(actionStartActivity(MainActivity.openTask(context, task.id)))) {
            Text(task.title, style = text(16, ink), maxLines = 2)
            val late = !day && task.dueDate != null && task.dueDate!! < today
            val detail = if (day) listOfNotNull(entry.time?.let(Format::time), data.list(task.listId)?.name).joinToString("  ·  ") else Format.due(task, today)
            if (!detail.isNullOrEmpty()) Text(detail, style = text(13, if (late) both { it.late } else muted, bold = false), maxLines = 1)
        }
        Icon(
            if (task.starred) R.drawable.ic_star else R.drawable.ic_star_outline,
            if (task.starred) "Togli la stella a ${task.title}" else "Metti la stella a ${task.title}",
            mark, GlanceModifier.clickable(actionRunCallback<StarAction>(target)),
        )
    }
}

@Composable
private fun Icon(resource: Int, label: String, tint: ColorProvider, modifier: GlanceModifier) {
    Box(modifier.size(44.dp).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Image(ImageProvider(resource), null, GlanceModifier.size(26.dp), colorFilter = ColorFilter.tint(tint))
    }
}

private val TASK = ActionParameters.Key<String>("attivita")
private val VIEW = ActionParameters.Key<String>("vista")
private val OPEN = ActionParameters.Key<Boolean>("aperto")

/** Apre o chiude l'elenco delle liste dentro il widget. */
class ChooserAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPrefs.setChoosing(GlanceAppWidgetManager(context).getAppWidgetId(glanceId), parameters[OPEN] ?: return)
        TaskWidget().update(context, glanceId)
    }
}

class ChooseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val widget = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
        WidgetPrefs(context).setView(widget, parameters[VIEW] ?: return)
        WidgetPrefs.setChoosing(widget, false)
        TaskWidget().update(context, glanceId)
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) = Effects.run(context)
}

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
