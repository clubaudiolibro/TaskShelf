package it.clubaudiolibro.taskshelf.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import it.clubaudiolibro.taskshelf.AppViewModel
import it.clubaudiolibro.taskshelf.core.Dataset
import it.clubaudiolibro.taskshelf.core.SortMode
import it.clubaudiolibro.taskshelf.core.Task
import it.clubaudiolibro.taskshelf.core.Views
import it.clubaudiolibro.taskshelf.ui.Routes
import it.clubaudiolibro.taskshelf.ui.components.ChoiceDialog
import it.clubaudiolibro.taskshelf.ui.components.EmptyNote
import it.clubaudiolibro.taskshelf.ui.components.Pill
import it.clubaudiolibro.taskshelf.ui.components.ScreenTitle
import it.clubaudiolibro.taskshelf.ui.components.ShelfDialog
import it.clubaudiolibro.taskshelf.ui.components.StepTree
import it.clubaudiolibro.taskshelf.ui.components.SwipeRow
import it.clubaudiolibro.taskshelf.ui.components.TaskLine
import it.clubaudiolibro.taskshelf.ui.components.taskMeta
import it.clubaudiolibro.taskshelf.ui.theme.Shelf
import java.time.LocalDate
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private val sortNames = listOf(
    SortMode.DAY to "Giorno",
    SortMode.PRIORITY to "Priorità",
    SortMode.STARRED to "Prima le importanti",
    SortMode.NAME to "Nome",
    SortMode.CREATED to "Prima le più recenti",
)

/** Una lista, un'etichetta o una vista come "Importanti". */
@Composable
fun ListScreen(model: AppViewModel, data: Dataset, today: LocalDate, view: String, open: (String) -> Unit, switch: (String) -> Unit, back: () -> Unit) {
    val list = data.list(Views.listId(view))
    // eliminata, qui o ripristinando un backup
    if (!Views.exists(data, view)) {
        LaunchedEffect(Unit) { back() }
        return
    }
    val sort = Views.sortOf(data, view)
    val tasks = remember(data, view, today) { Views.open(data, view, today) }
    val completed = remember(data, view, today) { Views.completed(data, view, today) }
    val groups = remember(tasks, today) { Views.groups(tasks, today) }
    // le attività senza data si riordinano trascinandole
    var loose by remember { mutableStateOf(groups[Views.Group.UNDATED].orEmpty()) }
    LaunchedEffect(groups) { loose = groups[Views.Group.UNDATED].orEmpty() }

    var menu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf("") }
    var showDone by rememberSaveable { mutableStateOf(view == Views.COMPLETED) }
    val colors = Shelf.colors
    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        val a = loose.indexOfFirst { it.id == from.key }
        val b = loose.indexOfFirst { it.id == to.key }
        if (a >= 0 && b >= 0) loose = loose.toMutableList().apply { add(b, removeAt(a)) }
    }

    @Composable
    fun Line(task: Task, group: Views.Group?, modifier: Modifier = Modifier) = SwipeRow({ model.toggleMyDay(task) }, { model.delete(listOf(task)) }) {
        val steps = data.stepsOf(task.id)
        Column(modifier.background(colors.page.back).padding(start = 22.dp, end = 12.dp)) {
            TaskLine(
                task, colors.page, taskMeta(data, task, today, showList = list == null, showDue = true, showDay = group != Views.Group.TODAY),
                onOpen = { open(Routes.task(task.id)) }, onDone = { model.toggleDone(task) },
                onStar = { model.edit(task) { it.copy(starred = !it.starred) } },
                late = !task.done && task.dueDate != null && task.dueDate!! < today,
                expanded = if (steps.isEmpty()) null else task.expanded,
                onExpand = { model.edit(task) { it.copy(expanded = !it.expanded) } },
            )
            if (task.expanded && steps.isNotEmpty()) StepTree(
                steps, onOpen = { open(Routes.task(task.id)) },
                onDone = { step -> model.change { setStepDone(step.id, !step.done) } },
                onExpand = { step -> model.change { editStep(step.id) { it.copy(expanded = !it.expanded) } } },
            )
        }
    }

    /** La barra colorata a sinistra del gruppo: arrotondata solo in cima e in fondo. */
    fun Modifier.groupBar(color: Color, first: Boolean, last: Boolean) = drawBehind {
        val radius = 6.dp.toPx()
        val top = if (first) 0f else -radius * 2
        val bottom = size.height + if (last) 0f else radius * 2
        drawContext.canvas.save()
        drawContext.canvas.clipRect(0f, 0f, size.width, size.height)
        drawRoundRect(color, Offset(-radius, top), Size(12.dp.toPx() + radius, bottom - top), CornerRadius(radius))
        drawContext.canvas.restore()
    }

    Column(Modifier.fillMaxSize()) {
        ScreenTitle(Views.title(data, view), if (list == null) back else null) {
            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, "Opzioni") }
            DropdownMenu(menu, { menu = false }) {
                if (view != Views.COMPLETED) DropdownMenuItem({ Text("Ordina") }, { menu = false; dialog = "sort" })
                if (list != null) DropdownMenuItem({ Text("Modifica lista") }, { menu = false; dialog = "edit" })
                DropdownMenuItem({ Text("Elimina le completate") }, { menu = false; dialog = "clear" }, enabled = completed.isNotEmpty())
                if (list != null) DropdownMenuItem({ Text("Elimina lista") }, { menu = false; dialog = "delete" })
            }
        }
        if (list != null) ListPills(data, list.id, switch)
        LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = PaddingValues(bottom = 24.dp)) {
            if (tasks.isEmpty() && (completed.isEmpty() || view != Views.COMPLETED)) item("vuota") {
                EmptyNote(
                    when {
                        view == Views.COMPLETED -> "Qui trovi le attività completate."
                        completed.isNotEmpty() -> "Tutto fatto."
                        else -> "Ancora niente qui. Tocca + per aggiungere."
                    },
                )
            }
            if (sort == SortMode.DAY) groups.forEach { (group, dated) ->
                val shown = if (group == Views.Group.UNDATED) loose else dated
                // una lista senza date, come la spesa, non ha bisogno del titolo
                val titled = groups.size > 1 || group != Views.Group.UNDATED
                val bar = when (group) {
                    Views.Group.LATE -> colors.late
                    Views.Group.TODAY -> colors.afternoon.back
                    Views.Group.NEXT -> colors.morning.back
                    Views.Group.UNDATED -> colors.line
                }
                if (titled) item("g:$group") {
                    Text(group.title, Modifier.fillMaxWidth().padding(top = 14.dp).groupBar(bar, true, false).padding(start = 30.dp, top = 2.dp, bottom = 2.dp), style = Shelf.group)
                }
                itemsIndexed(shown, { _, t -> t.id }) { i, task ->
                    val edge = Modifier.groupBar(bar, !titled && i == 0, i == shown.lastIndex)
                    if (group == Views.Group.UNDATED && list != null) ReorderableItem(reorder, task.id) {
                        androidx.compose.foundation.layout.Box(edge.padding(start = 12.dp)) {
                            Line(task, group, Modifier.longPressDraggableHandle(onDragStopped = { model.change { orderTasks(loose.map { it.id }) } }))
                        }
                    } else androidx.compose.foundation.layout.Box(edge.padding(start = 12.dp)) { Line(task, group) }
                }
            } else if (view != Views.COMPLETED) items(tasks, { it.id }) { Line(it, null) }

            if (completed.isNotEmpty()) {
                if (view != Views.COMPLETED) item("completate") {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp).clickable { showDone = !showDone }.padding(horizontal = Shelf.margin).heightIn(min = 52.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(if (showDone) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight, null)
                        Text("Completate, ${completed.size}", style = Shelf.time.copy(fontSize = Shelf.body.fontSize))
                    }
                }
                if (showDone) items(completed, { "c:" + it.id }) { Line(it, null) }
            }
        }
    }

    val close = { dialog = "" }
    when (dialog) {
        "sort" -> ChoiceDialog("Ordina per", sortNames, sort, close) { close(); model.change { setSort(view, it) } }
        "edit" -> if (list != null) ListDialog(list, data.folders, close) { close(); model.change { putList(it) } }
        "clear" -> ShelfDialog("Eliminare le attività completate?", close, "Elimina", onConfirm = { close(); model.delete(completed) }) {
            Text("Ne verranno eliminate ${completed.size}. Spariscono anche dal calendario di Google, se è collegato.")
        }
        "delete" -> if (list != null) ShelfDialog("Eliminare la lista «${list.name}»?", close, "Elimina", onConfirm = {
            close()
            model.change { removeList(list.id) }
        }) { Text("Si eliminano anche tutte le sue attività (${data.tasks.count { it.listId == list.id }}). Non si può annullare.") }
    }
}

/** Le liste una accanto all'altra, per passare in fretta da una all'altra. */
@Composable
private fun ListPills(data: Dataset, current: String, switch: (String) -> Unit) {
    val state = rememberLazyListState(data.lists.indexOfFirst { it.id == current }.coerceAtLeast(0))
    LazyRow(
        Modifier.fillMaxWidth(), state, contentPadding = PaddingValues(start = Shelf.margin, end = Shelf.margin, top = 4.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(data.lists, { it.id }) { list ->
            val count = data.tasks.count { it.listId == list.id && !it.done }
            Pill(if (count > 0) "${list.name} $count" else list.name, list.id == current) { if (list.id != current) switch(Routes.view(Views.list(list.id))) }
        }
    }
}
