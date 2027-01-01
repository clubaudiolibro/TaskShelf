package it.clubaudiolibro.taskshelf.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.clubaudiolibro.taskshelf.core.Dataset
import it.clubaudiolibro.taskshelf.core.DayEntry
import it.clubaudiolibro.taskshelf.core.DayPart
import it.clubaudiolibro.taskshelf.core.Format
import it.clubaudiolibro.taskshelf.core.Priority
import it.clubaudiolibro.taskshelf.core.Recurrence
import it.clubaudiolibro.taskshelf.core.Task
import it.clubaudiolibro.taskshelf.ui.theme.Paper
import it.clubaudiolibro.taskshelf.ui.theme.Shelf
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.launch

val Priority.label: String
    get() = when (this) {
        Priority.NONE -> "Nessuna"
        Priority.LOW -> "Bassa"
        Priority.MEDIUM -> "Media"
        Priority.HIGH -> "Alta"
    }

/** I dettagli sotto il titolo, in parole. */
fun taskMeta(data: Dataset, task: Task, today: LocalDate, showList: Boolean, showDue: Boolean, showDay: Boolean = true): String = buildList {
    if (showList) data.list(task.listId)?.let { add(it.name) }
    if (showDue && task.dueDate != null) {
        val day = Format.day(task.dueDate!!, today).takeIf { showDay }?.let { if (isEmpty()) it else it.replaceFirstChar(Char::lowercase) }
        listOfNotNull(day, task.dueTime?.let(Format::time)).forEach(::add)
    }
    if (showDue) task.recurrence?.let { add(it.describe().replaceFirstChar(Char::lowercase)) }
    val steps = data.stepsOf(task.id)
    if (steps.isNotEmpty()) add("${steps.count { it.done }} di ${steps.size} fatte")
    if (task.priority != Priority.NONE) add("priorità ${task.priority.label.lowercase()}")
    data.tagsOf(task.id).forEach { add("#${it.name}") }
}.joinToString(", ").replaceFirstChar(Char::uppercase)

/** Una riga con casella, titolo, dettagli e stellina; con [time] ha davanti la colonna dell'ora. */
@Composable
fun TaskLine(
    task: Task,
    paper: Paper,
    meta: String,
    onOpen: () -> Unit,
    onDone: () -> Unit,
    onStar: () -> Unit,
    modifier: Modifier = Modifier,
    time: String? = null,
    late: Boolean = false,
    /** Una ripetizione futura: si apre ma non si può ancora spuntare. */
    preview: Boolean = false,
    /** null quando non c'è niente da espandere. */
    expanded: Boolean? = null,
    onExpand: () -> Unit = {},
) {
    Row(modifier.fillMaxWidth().clickable(onClick = onOpen).heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
        if (time != null) Text(time, Modifier.width(48.dp), style = Shelf.time, color = paper.muted, maxLines = 1)
        if (preview) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Repeat, "Ripetizione futura", Modifier.size(22.dp), tint = paper.muted) }
        else DoneMark(task.done, paper, if (task.done) "Segna ${task.title} come da fare" else "Completa ${task.title}", onToggle = onDone)
        Column(Modifier.weight(1f).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val style = if (time != null) Shelf.bandRow else Shelf.row
            Text(
                task.title, maxLines = 3, overflow = TextOverflow.Ellipsis, color = if (task.done) paper.muted else paper.ink,
                style = if (task.done) style.copy(fontWeight = FontWeight.Medium, textDecoration = TextDecoration.LineThrough) else style,
            )
            if (meta.isNotEmpty()) Text(meta, style = Shelf.detail, color = if (late) Shelf.colors.late else paper.muted)
        }
        if (expanded != null) NodeArrow(expanded, task.title, paper, onExpand)
        StarButton(task.starred, paper, onStar)
    }
}

/** Le tre fasce; quelle vuote mostrano solo il titolo, a meno che [compact] non le tolga. */
@Composable
fun DayBands(entries: List<DayEntry>, compact: Boolean, row: @Composable (DayEntry, Paper) -> Unit) {
    DayPart.entries.forEach { part ->
        val inside = entries.filter { it.part == part }
        if (compact && inside.isEmpty()) return@forEach
        val paper = Shelf.colors.of(part)
        Column(Modifier.fillMaxWidth().background(paper.back).padding(top = if (compact) 6.dp else 16.dp, bottom = if (compact) 6.dp else 16.dp)) {
            if (!compact) Text(part.title, Modifier.padding(start = Shelf.margin, bottom = 4.dp), style = Shelf.band, color = paper.ink)
            inside.forEach { entry -> key(entry.task.id, entry.preview) { row(entry, paper) } }
        }
    }
}

/** A destra "Il mio giorno", a sinistra elimina. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeRow(onMyDay: () -> Unit, onDelete: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(
        state,
        backgroundContent = {
            val right = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            if (state.dismissDirection == SwipeToDismissBoxValue.Settled) return@SwipeToDismissBox
            Box(
                Modifier.fillMaxSize().background(if (right) Shelf.colors.soft else MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 24.dp),
                contentAlignment = if (right) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(
                    if (right) Icons.Rounded.WbSunny else Icons.Rounded.Delete, null,
                    tint = if (right) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        },
        onDismiss = { value ->
            if (value == SwipeToDismissBoxValue.StartToEnd) onMyDay() else onDelete()
            scope.launch { state.reset() }
        },
    ) { content() }
}

/** Quello che si può scegliere già mentre si scrive un'attività nuova. */
data class Draft(
    val title: String,
    val dueDate: LocalDate? = null,
    val dueTime: LocalTime? = null,
    val reminderAt: LocalDateTime? = null,
    val recurrence: Recurrence? = null,
    val starred: Boolean = false,
) {
    fun applyTo(task: Task, today: LocalDate): Task {
        val due = dueDate ?: recurrence?.first(today)
        return task.copy(
            dueDate = due, dueTime = dueTime, reminderAt = reminderAt, starred = starred || task.starred,
            recurrence = due?.let { recurrence?.anchoredTo(it) },
        )
    }
}

/** Il foglio per aggiungere: titolo, lista e tutto quello che si può già scegliere. */
@Composable
fun QuickAdd(
    data: Dataset,
    today: LocalDate,
    /** null quando la lista si può scegliere qui. */
    listId: String?,
    due: LocalDate?,
    modifier: Modifier = Modifier,
    onAdd: (String?, Draft) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var list by rememberSaveable { mutableStateOf(listId ?: data.defaultList?.id) }
    var draft by remember { mutableStateOf(Draft("", due)) }
    var asking by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun send() {
        if (title.isBlank()) return
        onAdd(list, draft.copy(title = title.trim()))
        title = ""
        draft = Draft("", due)
    }
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().background(Shelf.colors.soft, CircleShape).padding(start = 8.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            val clear = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            )
            TextField(
                title, { title = it }, Modifier.weight(1f).focusRequester(focus), colors = clear, singleLine = true, textStyle = Shelf.row,
                placeholder = { Text("Aggiungi un'attività", style = Shelf.row) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { send() }),
            )
            FilledIconButton(::send, enabled = title.isNotBlank()) { Icon(Icons.Rounded.ArrowUpward, "Salva attività") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val day = draft.dueDate?.let { Format.day(it, today) + (draft.dueTime?.let { t -> ", ${Format.time(t)}" } ?: "") }
            Option(data.list(list)?.name ?: "Lista", false, Icons.AutoMirrored.Rounded.List) { asking = "list" }
            Option(day ?: "Scadenza", day != null, Icons.Rounded.Event) { asking = "due" }
            Option(draft.reminderAt?.let { Format.moment(it, today) } ?: "Promemoria", draft.reminderAt != null, Icons.Rounded.Notifications) { asking = "reminder" }
            Option(draft.recurrence?.describe() ?: "Ripeti", draft.recurrence != null, Icons.Rounded.Repeat) { asking = "repeat" }
            Option("Importante", draft.starred, Icons.Rounded.StarBorder) { draft = draft.copy(starred = !draft.starred) }
        }
    }
    val close = { asking = "" }
    val askPermission = rememberNotificationPermission(LocalContext.current)
    when (asking) {
        "list" -> ChoiceDialog("In quale lista", data.lists.map { it.id to it.name }, list, close) { list = it; close() }
        "due" -> DueDialog(draft.dueDate, draft.dueTime, today, close) { d, t -> draft = draft.copy(dueDate = d, dueTime = t); close() }
        "reminder" -> ReminderDialog(draft.reminderAt, draft.dueDate, LocalDateTime.now(), close) {
            draft = draft.copy(reminderAt = it); close()
            if (it != null) askPermission()
        }
        "repeat" -> RecurrenceDialog(draft.recurrence, close) { draft = draft.copy(recurrence = it); close() }
    }
}

@Composable
private fun Option(text: String, on: Boolean, icon: ImageVector, onClick: () -> Unit) {
    FilterChip(on, onClick, { Text(text) }, leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) })
}
