package it.clubaudiolibro.taskshelf.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInbox
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.clubaudiolibro.taskshelf.AppViewModel
import it.clubaudiolibro.taskshelf.core.Dataset
import it.clubaudiolibro.taskshelf.core.Folder
import it.clubaudiolibro.taskshelf.core.TaskList
import it.clubaudiolibro.taskshelf.core.Views
import it.clubaudiolibro.taskshelf.ui.Routes
import it.clubaudiolibro.taskshelf.ui.components.FieldRow
import it.clubaudiolibro.taskshelf.ui.components.ListBadge
import it.clubaudiolibro.taskshelf.ui.components.ListIcons
import it.clubaudiolibro.taskshelf.ui.components.Pill
import it.clubaudiolibro.taskshelf.ui.components.ScreenTitle
import it.clubaudiolibro.taskshelf.ui.components.SectionTitle
import it.clubaudiolibro.taskshelf.ui.components.ShelfDialog
import it.clubaudiolibro.taskshelf.ui.components.TintPicker
import it.clubaudiolibro.taskshelf.ui.theme.Shelf
import java.time.LocalDate
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

fun viewIcon(view: String): ImageVector = when (view) {
    Views.MY_DAY -> Icons.Rounded.WbSunny
    Views.STARRED -> Icons.Rounded.Star
    Views.PLANNED -> Icons.Rounded.Event
    Views.COMPLETED -> Icons.Rounded.CheckCircle
    else -> Icons.Rounded.AllInbox
}

/** Le righe trascinabili: prima le liste sciolte, poi ogni cartella con le sue. */
sealed interface HomeRow {
    val key: String
    data class Header(val folder: Folder, val count: Int) : HomeRow { override val key get() = "f:${folder.id}" }
    data class Item(val list: TaskList) : HomeRow { override val key get() = "l:${list.id}" }
}

fun homeRows(data: Dataset): List<HomeRow> = buildList {
    val known = data.folders.map { it.id }.toSet()
    data.lists.filter { it.folderId !in known }.forEach { add(HomeRow.Item(it)) }
    data.folders.forEach { folder ->
        val inside = data.lists.filter { it.folderId == folder.id }
        add(HomeRow.Header(folder, inside.size))
        if (!folder.collapsed) inside.forEach { add(HomeRow.Item(it)) }
    }
}

/** Ordine e cartella delle liste dopo un trascinamento; quelle nelle cartelle chiuse restano dove sono. */
fun homeOrder(rows: List<HomeRow>, data: Dataset): List<Pair<String, String?>> = buildList {
    var folder: String? = null
    rows.forEach { row ->
        when (row) {
            is HomeRow.Item -> add(row.list.id to folder)
            is HomeRow.Header -> {
                folder = row.folder.id
                if (row.folder.collapsed) data.lists.filter { it.folderId == folder }.forEach { add(it.id to folder) }
            }
        }
    }
}

@Composable
fun ListsScreen(model: AppViewModel, data: Dataset, today: LocalDate, open: (String) -> Unit) {
    var newList by remember { mutableStateOf(false) }
    var editFolder by remember { mutableStateOf<Folder?>(null) }
    var removeFolder by remember { mutableStateOf<Folder?>(null) }
    var rows by remember { mutableStateOf(homeRows(data)) }
    LaunchedEffect(data.lists, data.folders) { rows = homeRows(data) }

    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        val a = rows.indexOfFirst { it.key == from.key }
        val b = rows.indexOfFirst { it.key == to.key }
        if (a >= 0 && b >= 0) rows = rows.toMutableList().apply { add(b, removeAt(a)) }
    }
    LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = PaddingValues(bottom = 24.dp)) {
        item("titolo") { ScreenTitle("Liste") { IconButton({ open(Routes.SETTINGS) }) { Icon(Icons.Rounded.Settings, "Impostazioni") } } }
        items(rows, { it.key }) { row ->
            ReorderableItem(reorder, row.key) {
                when (row) {
                    is HomeRow.Header -> FolderHeader(
                        row,
                        onToggle = { model.change { putFolder(row.folder.copy(collapsed = !row.folder.collapsed)) } },
                        onRename = { editFolder = row.folder },
                        onRemove = { removeFolder = row.folder },
                    )
                    is HomeRow.Item -> ListLine(
                        row.list, data.tasks.count { it.listId == row.list.id && !it.done },
                        Modifier.longPressDraggableHandle(onDragStopped = { model.change { orderLists(homeOrder(rows, data)) } }),
                    ) { open(Routes.view(Views.list(row.list.id))) }
                }
            }
        }
        item("nuove") {
            Row(Modifier.padding(horizontal = Shelf.margin, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Nuova lista", false) { newList = true }
                Pill("Nuova cartella", false) { editFolder = Folder(name = "") }
            }
        }
        item("viste") {
            Column {
                SectionTitle("Viste", Modifier.padding(horizontal = Shelf.margin))
                listOf(Views.STARRED, Views.PLANNED, Views.ALL, Views.COMPLETED).forEach { view ->
                    val count = Views.open(data, view, today).size
                    FieldRow(viewIcon(view), Views.title(data, view), value = if (count > 0) "$count" else null, onClick = { open(Routes.view(view)) })
                }
            }
        }
        if (data.tags.isNotEmpty()) item("etichette") {
            Column(Modifier.padding(horizontal = Shelf.margin)) {
                SectionTitle("Etichette")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    data.tags.forEach { tag -> Pill("#${tag.name}", false) { open(Routes.view(Views.tag(tag.id))) } }
                }
            }
        }
    }
    if (newList) ListDialog(TaskList(name = "", color = data.lists.size % Shelf.tintCount), data.folders, { newList = false }) {
        newList = false
        model.change { putList(it) }
    }
    editFolder?.let { folder ->
        NameDialog(if (folder.name.isEmpty()) "Nuova cartella" else "Rinomina cartella", folder.name, { editFolder = null }) { name ->
            editFolder = null
            model.change { putFolder(folder.copy(name = name)) }
        }
    }
    removeFolder?.let { folder ->
        ShelfDialog("Eliminare la cartella «${folder.name}»?", { removeFolder = null }, "Elimina", onConfirm = {
            removeFolder = null
            model.change { removeFolder(folder.id) }
        }) { Text("Le liste che contiene restano, fuori dalla cartella.") }
    }
}

@Composable
private fun ListLine(list: TaskList, count: Int, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().background(Shelf.colors.page.back).clickable(onClick = onClick)
            .padding(start = if (list.folderId != null) 44.dp else Shelf.margin, end = Shelf.margin, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ListBadge(ListIcons.of(list.icon), Shelf.tint(list.color), 40.dp)
        Text(list.name, Modifier.weight(1f), style = Shelf.bandRow, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (count > 0) Text("$count", style = Shelf.time, color = Shelf.colors.page.muted)
    }
}

@Composable
private fun FolderHeader(row: HomeRow.Header, onToggle: () -> Unit, onRename: () -> Unit, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().background(Shelf.colors.page.back).clickable(onClick = onToggle).padding(start = Shelf.margin, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(row.folder.name, Modifier.weight(1f), style = Shelf.group, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (row.folder.collapsed && row.count > 0) Text("${row.count}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(if (row.folder.collapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess, if (row.folder.collapsed) "Apri" else "Chiudi")
        Box {
            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, "Opzioni della cartella ${row.folder.name}") }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text("Rinomina") }, { menu = false; onRename() })
                DropdownMenuItem({ Text("Elimina") }, { menu = false; onRemove() })
            }
        }
    }
}

@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    ShelfDialog(title, onDismiss, "Salva", name.isNotBlank(), { onSave(name.trim()) }) {
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Nome") }, singleLine = true)
    }
}

/** Nome, colore, icona, sottolivelli e cartella di una lista. */
@Composable
fun ListDialog(list: TaskList, folders: List<Folder>, onDismiss: () -> Unit, onSave: (TaskList) -> Unit) {
    var edited by remember { mutableStateOf(list) }
    ShelfDialog(
        if (list.name.isEmpty()) "Nuova lista" else "Modifica lista", onDismiss, "Salva", edited.name.isNotBlank(),
        { onSave(edited.copy(name = edited.name.trim())) },
    ) {
        OutlinedTextField(edited.name, { edited = edited.copy(name = it) }, Modifier.fillMaxWidth(), label = { Text("Nome") }, singleLine = true)
        Text("Colore", style = MaterialTheme.typography.titleSmall)
        TintPicker(edited.color) { edited = edited.copy(color = it) }
        Text("Icona", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ListIcons.all.forEach { entry ->
                val on = entry.key == edited.icon
                Box(
                    Modifier.size(44.dp).clip(MaterialTheme.shapes.small)
                        .selectable(on, role = Role.RadioButton) { edited = edited.copy(icon = entry.key) }
                        .semantics { contentDescription = entry.label },
                    contentAlignment = Alignment.Center,
                ) { ListBadge(entry.image, if (on) Shelf.tint(edited.color) else MaterialTheme.colorScheme.outline, 40.dp) }
            }
        }
        Text("Sottolivelli", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (0..TaskList.MAX_STEP_LEVELS).forEach { levels ->
                androidx.compose.material3.FilterChip(edited.stepLevels == levels, { edited = edited.copy(stepLevels = levels) }, { Text(if (levels == 0) "Nessuno" else "$levels") })
            }
        }
        Text(
            when {
                edited.stepLevels < list.stepLevels -> "Le sottoattività dei livelli tolti restano salvate ma nascoste: tornano se rialzi il numero."
                edited.stepLevels == 0 -> "Le attività non hanno sottoattività."
                edited.stepLevels == 1 -> "Ogni attività può avere sottoattività."
                else -> "Ogni sottoattività può contenerne altre, da espandere e comprimere."
            },
            style = Shelf.detail, color = Shelf.colors.page.muted,
        )
        if (folders.isNotEmpty()) {
            Text("Cartella", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf(null) + folders).forEach { folder ->
                    androidx.compose.material3.FilterChip(edited.folderId == folder?.id, { edited = edited.copy(folderId = folder?.id) }, { Text(folder?.name ?: "Nessuna") })
                }
            }
        }
    }
}
