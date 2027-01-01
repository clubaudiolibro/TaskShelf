package it.clubaudiolibro.taskshelf.ui.screens

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import it.clubaudiolibro.taskshelf.AppViewModel
import it.clubaudiolibro.taskshelf.core.Dataset
import it.clubaudiolibro.taskshelf.core.DayPart
import it.clubaudiolibro.taskshelf.core.Format
import it.clubaudiolibro.taskshelf.core.Priority
import it.clubaudiolibro.taskshelf.core.Step
import it.clubaudiolibro.taskshelf.core.Tag
import it.clubaudiolibro.taskshelf.core.Task
import it.clubaudiolibro.taskshelf.data.CalendarSync
import it.clubaudiolibro.taskshelf.ui.components.ChoiceDialog
import it.clubaudiolibro.taskshelf.ui.components.DoneMark
import it.clubaudiolibro.taskshelf.ui.components.DueDialog
import it.clubaudiolibro.taskshelf.ui.components.FieldRow
import it.clubaudiolibro.taskshelf.ui.components.NodeArrow
import it.clubaudiolibro.taskshelf.ui.components.RecurrenceDialog
import it.clubaudiolibro.taskshelf.ui.components.ReminderDialog
import it.clubaudiolibro.taskshelf.ui.components.SectionTitle
import it.clubaudiolibro.taskshelf.ui.components.ShelfDialog
import it.clubaudiolibro.taskshelf.ui.components.StarButton
import it.clubaudiolibro.taskshelf.ui.components.label
import it.clubaudiolibro.taskshelf.ui.components.nodeLine
import it.clubaudiolibro.taskshelf.ui.components.rememberNotificationPermission
import it.clubaudiolibro.taskshelf.ui.components.stepCount
import it.clubaudiolibro.taskshelf.ui.components.stepLabel
import it.clubaudiolibro.taskshelf.ui.theme.Shelf
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Tutto di un'attività; ogni modifica si salva da sola. */
@Composable
fun TaskScreen(model: AppViewModel, data: Dataset, today: LocalDate, id: String, back: () -> Unit) {
    val task = data.task(id)
    if (task == null) {
        LaunchedEffect(Unit) { back() }
        return
    }
    val list = data.list(task.listId)
    val colors = Shelf.colors
    var dialog by remember { mutableStateOf("") }
    val context = LocalContext.current
    val askPermission = rememberNotificationPermission(context)
    val calendarOn = remember { CalendarSync(context, model.store).enabled }
    // la testata ha il colore del momento in cui va fatta
    val time = task.dueTime ?: task.reminderAt?.toLocalTime()
    val paper = time?.let { colors.of(DayPart.of(it)) } ?: colors.page.copy(back = colors.soft)

    // ora e batteria del telefono si leggono anche sopra la testata colorata
    val window = LocalActivity.current?.window
    val darkIcons = paper.back.luminance() > 0.4f
    val usual = colors.page.back.luminance() > 0.4f
    DisposableEffect(window, darkIcons, usual) {
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        bars?.isAppearanceLightStatusBars = darkIcons
        onDispose { bars?.isAppearanceLightStatusBars = usual }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxWidth().background(paper.back).statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) { Icon(Icons.Rounded.ChevronLeft, "Indietro", Modifier.size(30.dp), tint = paper.ink) }
                Text(
                    list?.name.orEmpty(), Modifier.weight(1f).clickable(onClickLabel = "Sposta in un'altra lista") { dialog = "list" }.padding(vertical = 12.dp),
                    style = Shelf.time.copy(fontSize = Shelf.body.fontSize), color = paper.ink,
                )
                IconButton({ model.delete(listOf(task)) }) { Icon(Icons.Rounded.Delete, "Elimina attività", tint = paper.ink) }
                StarButton(task.starred, paper) { model.edit(task) { it.copy(starred = !it.starred) } }
            }
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DoneMark(task.done, paper, if (task.done) "Segna come da fare" else "Completa", size = 30.dp) { model.toggleDone(task) }
                PlainField(
                    task.id, task.title, "Titolo", Modifier.weight(1f).padding(top = 7.dp, end = 12.dp),
                    Shelf.taskTitle.copy(color = paper.ink, textDecoration = if (task.done) TextDecoration.LineThrough else null), multiline = false,
                ) { text -> if (text.isNotBlank()) model.edit(task) { it.copy(title = text) } }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            ReminderBands(task, today, onOther = { dialog = "reminder" }) { at ->
                model.edit(task) { it.copy(reminderAt = at) }
                if (at != null) askPermission()
            }
            val scheduled = task.dueDate == today || task.reminderAt?.toLocalDate() == today
            FieldRow(
                Icons.Rounded.WbSunny, "Il mio giorno", value = if (scheduled || task.myDay == today) "Oggi" else "Aggiungi",
                onClick = if (scheduled) null else ({ model.toggleMyDay(task) }),
            )
            FieldRow(Icons.Rounded.Event, "Scadenza", value = Format.due(task, today) ?: "Nessuna", onClick = { dialog = "due" })
            FieldRow(Icons.Rounded.Repeat, "Ripeti", value = task.recurrence?.describe() ?: "Mai", onClick = { dialog = "repeat" })
            FieldRow(
                Icons.Rounded.CalendarMonth, "Google Calendar",
                value = if (!calendarOn) "Non collegato" else if (task.dueDate == null) "Serve una scadenza" else "Nel calendario",
            )
            FieldRow(Icons.Rounded.Flag, "Priorità", value = task.priority.label, onClick = { dialog = "priority" })
            FieldRow(
                Icons.AutoMirrored.Rounded.Label, "Etichette", value = data.tagsOf(task.id).joinToString(", ") { it.name }.ifEmpty { "Nessuna" },
                onClick = { dialog = "tags" },
            )
            val levels = data.stepLevels(task.id)
            if (levels > 0) {
                SectionTitle("Sottoattività", Modifier.padding(start = Shelf.margin))
                StepEditor(model, task.id, data.stepsOf(task.id), nested = levels > 1)
            }
            PlainField(
                task.id, task.note, "Note", Modifier.padding(horizontal = Shelf.margin, vertical = 12.dp).fillMaxWidth()
                    .background(colors.soft, RoundedCornerShape(18.dp)).padding(horizontal = 18.dp, vertical = 14.dp),
                Shelf.body.copy(color = colors.page.ink), multiline = true,
            ) { text -> model.edit(task) { it.copy(note = text) } }
            fun day(millis: Long) = Format.day(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate(), today).lowercase()
            Text(
                task.completedAt?.let { "Completata ${day(it)}" } ?: "Creata ${day(task.createdAt)}",
                Modifier.padding(start = Shelf.margin), style = Shelf.detail, color = colors.page.muted,
            )
        }
    }

    val close = { dialog = "" }
    when (dialog) {
        "list" -> ChoiceDialog("Sposta in", data.lists.map { it.id to it.name }, task.listId, close) { target -> close(); model.edit(task) { it.copy(listId = target) } }
        "due" -> DueDialog(task.dueDate, task.dueTime, today, close) { d, t -> close(); model.edit(task) { it.copy(dueDate = d, dueTime = t) } }
        "reminder" -> ReminderDialog(task.reminderAt, task.dueDate, LocalDateTime.now(), close) { at ->
            close()
            model.edit(task) { it.copy(reminderAt = at) }
            if (at != null) askPermission()
        }
        "repeat" -> RecurrenceDialog(task.recurrence, close) { rule ->
            close()
            // una ripetizione ha bisogno di una scadenza da cui partire
            model.edit(task) { it.copy(recurrence = rule, dueDate = it.dueDate ?: rule?.first(today)) }
        }
        "priority" -> ChoiceDialog("Priorità", Priority.entries.reversed().map { it to it.label }, task.priority, close) { p -> close(); model.edit(task) { it.copy(priority = p) } }
        "tags" -> TagDialog(model, data, task, close)
    }
}

/** Il promemoria con un tocco: mattina, pomeriggio o sera del giorno giusto. */
@Composable
private fun ReminderBands(task: Task, today: LocalDate, onOther: () -> Unit, onPick: (LocalDateTime?) -> Unit) {
    val colors = Shelf.colors
    val now = LocalDateTime.now()
    val at = task.reminderAt
    Column(Modifier.padding(horizontal = Shelf.margin).padding(top = 14.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Quando ricordarmelo", Modifier.weight(1f), style = Shelf.group)
            TextButton(onOther) { Text(at?.let { Format.moment(it, today) } ?: "Altro", style = Shelf.time) }
        }
        Row(Modifier.clip(RoundedCornerShape(18.dp))) {
            DayPart.entries.forEach { part ->
                val paper = colors.of(part)
                val on = at != null && DayPart.of(at.toLocalTime()) == part
                // il giorno già scelto, o quello della scadenza, o il primo utile
                val day = at?.toLocalDate() ?: task.dueDate?.takeIf { it.atTime(part.usual) > now }
                    ?: if (today.atTime(part.usual) > now) today else today.plusDays(1)
                val shape = when (part) {
                    DayPart.MORNING -> RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp)
                    DayPart.EVENING -> RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp)
                    else -> RectangleShape
                }
                Column(
                    Modifier.weight(1f).heightIn(min = 74.dp).background(paper.back)
                        .then(if (on) Modifier.border(3.dp, if (part == DayPart.EVENING) colors.morning.back else colors.evening.back, shape) else Modifier)
                        .selectable(on) { onPick(if (on) null else day.atTime(part.usual)) }.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(part.title, style = Shelf.time.copy(fontWeight = FontWeight.ExtraBold), color = paper.ink, maxLines = 1, softWrap = false)
                    Text(Format.time(if (on) at.toLocalTime() else part.usual), style = Shelf.detail.copy(fontWeight = FontWeight.SemiBold), color = paper.ink)
                }
            }
        }
        task.snoozedUntil?.let { Text("Rimandato a ${Format.moment(it, today).lowercase()}", style = Shelf.detail, color = colors.page.muted) }
    }
}

/** Testo che si modifica sul posto. Quello scritto resta qui: il database lo segue, non lo precede. */
@Composable
private fun PlainField(key: String, value: String, label: String, modifier: Modifier, style: TextStyle, multiline: Boolean, onChange: (String) -> Unit) {
    var text by remember(key) { mutableStateOf(value) }
    BasicTextField(
        text, { new -> text = if (multiline) new else new.replace("\n", " "); onChange(text) },
        modifier.semantics { contentDescription = label },
        textStyle = style,
        cursorBrush = SolidColor(style.color),
        minLines = if (multiline) 3 else 1,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (multiline) ImeAction.Default else ImeAction.Done),
        decorationBox = { inner ->
            Box {
                if (text.isEmpty()) Text(label, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
                inner()
            }
        },
    )
}

/** Le sottoattività da modificare; con [nested] ognuna è un nodo che ne contiene altre. */
@Composable
private fun StepEditor(model: AppViewModel, taskId: String, steps: List<Step>, nested: Boolean) {
    val inside = steps.groupBy { it.parentId }
    val top = inside[null].orEmpty()
    Column(Modifier.padding(horizontal = 12.dp)) {
        top.forEachIndexed { i, step ->
            key(step.id) {
                val children = inside[step.id].orEmpty()
                StepRow(model, step, children, if (nested) top.getOrNull(i - 1) else null, nested)
                if (nested && step.expanded) Column(Modifier.nodeLine(24.dp, Shelf.colors.line).padding(start = 36.dp)) {
                    children.forEach { child -> key(child.id) { StepRow(model, child, emptyList(), null, false) } }
                    NewStep("Nuova sottoattività in ${step.title}", "Aggiungi qui dentro") { title -> model.change { addStep(taskId, title, step.id) } }
                }
            }
        }
        NewStep("Nuova sottoattività", "Aggiungi una sottoattività") { title -> model.change { addStep(taskId, title) } }
    }
}

/** [above] è il nodo precedente, dove la si può spostare; [node] se ha la freccia per aprirsi. */
@Composable
private fun StepRow(model: AppViewModel, step: Step, children: List<Step>, above: Step?, node: Boolean) {
    var menu by remember { mutableStateOf(false) }
    val paper = Shelf.colors.page
    Row(verticalAlignment = Alignment.CenterVertically) {
        DoneMark(step.done, paper, stepLabel(step), size = 22.dp) { model.change { setStepDone(step.id, !step.done) } }
        PlainField(
            step.id, step.title, "Sottoattività", Modifier.weight(1f),
            Shelf.body.copy(color = if (step.done) paper.muted else paper.ink, textDecoration = if (step.done) TextDecoration.LineThrough else null), multiline = false,
        ) { text -> if (text.isNotBlank()) model.change { editStep(step.id) { it.copy(title = text) } } }
        if (node) {
            if (children.isNotEmpty()) Text(stepCount(children), style = Shelf.detail, color = paper.muted)
            NodeArrow(step.expanded, step.title, paper) { model.change { editStep(step.id) { it.copy(expanded = !it.expanded) } } }
        }
        Box {
            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, "Opzioni di ${step.title}", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            DropdownMenu(menu, { menu = false }) {
                if (above != null && children.isEmpty()) DropdownMenuItem({ Text("Sposta dentro «${above.title}»", maxLines = 1, overflow = TextOverflow.Ellipsis) }, { menu = false; model.change { moveStep(step.id, above.id) } })
                if (step.parentId != null) DropdownMenuItem({ Text("Porta al primo livello") }, { menu = false; model.change { moveStep(step.id, null) } })
                DropdownMenuItem({ Text("Trasforma in attività") }, { menu = false; model.change { promoteStep(step.id) } })
                DropdownMenuItem({ Text(if (children.isEmpty()) "Elimina" else "Elimina con quelle dentro") }, { menu = false; model.change { removeStep(step.id) } })
            }
        }
    }
}

@Composable
private fun NewStep(label: String, hint: String, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    fun send() {
        if (text.isNotBlank()) onAdd(text)
        text = ""
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        Icon(Icons.Rounded.Add, null, Modifier.padding(12.dp), tint = MaterialTheme.colorScheme.primary)
        BasicTextField(
            text, { text = it }, Modifier.weight(1f).semantics { contentDescription = label },
            textStyle = Shelf.body.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { send() }),
            decorationBox = { inner ->
                Box {
                    if (text.isEmpty()) Text(hint, color = MaterialTheme.colorScheme.primary, style = Shelf.body)
                    inner()
                }
            },
        )
        if (text.isNotBlank()) IconButton(::send) { Icon(Icons.Rounded.Add, "Aggiungi", tint = MaterialTheme.colorScheme.primary) }
    }
}

@Composable
private fun TagDialog(model: AppViewModel, data: Dataset, task: Task, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    val on = data.tagsOf(task.id).map { it.id }.toSet()
    ShelfDialog("Etichette", onDismiss, dismiss = "Fatto") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            data.tags.forEach { tag ->
                FilterChip(tag.id in on, { model.change { setTag(task.id, tag.id, tag.id !in on) } }, { Text("#${tag.name}") })
            }
        }
        val clean = name.trim().trimStart('#')
        val known = data.tags.find { it.name.equals(clean, ignoreCase = true) }
        OutlinedTextField(
            name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Nuova etichetta") }, singleLine = true,
            trailingIcon = {
                if (clean.isNotEmpty()) IconButton({
                    val tag = known ?: Tag(name = clean, color = data.tags.size % Shelf.tintCount)
                    name = ""
                    model.change { if (known == null) putTag(tag); setTag(task.id, tag.id, true) }
                }) { Icon(Icons.Rounded.Add, "Crea etichetta") }
            },
        )
    }
}
