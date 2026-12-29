package it.clubaudiolibro.taskshelf.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import it.clubaudiolibro.taskshelf.core.DayPart
import it.clubaudiolibro.taskshelf.core.Format
import it.clubaudiolibro.taskshelf.core.Recurrence
import it.clubaudiolibro.taskshelf.core.RepeatUnit
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({ state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate()) } }) { Text("Conferma") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Annulla") } },
    ) { DatePicker(state) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    ShelfDialog("Scegli l'ora", onDismiss, "Conferma", onConfirm = { onPick(LocalTime.of(state.hour, state.minute)) }) {
        TimePicker(state)
    }
}

private fun nextMonday(today: LocalDate) = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))

/** Scadenza: scelte veloci, oppure il calendario; l'ora è facoltativa. */
@Composable
fun DueDialog(date: LocalDate?, time: LocalTime?, today: LocalDate, onDismiss: () -> Unit, onSave: (LocalDate?, LocalTime?) -> Unit) {
    var day by remember { mutableStateOf(date) }
    var hour by remember { mutableStateOf(time) }
    var calendar by remember { mutableStateOf(false) }
    var clock by remember { mutableStateOf(false) }
    ShelfDialog("Scadenza", onDismiss, "Salva", onConfirm = { onSave(day, hour.takeIf { day != null }) }) {
        val quick = listOf("Oggi" to today, "Domani" to today.plusDays(1), "Lunedì prossimo" to nextMonday(today)).distinctBy { it.second }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            quick.forEach { (label, value) -> FilterChip(day == value, { day = value }, { Text(label) }) }
            val other = day != null && quick.none { it.second == day }
            FilterChip(other, { calendar = true }, { Text(if (other) Format.day(day!!, today) else "Altra data") })
            if (day != null) FilterChip(false, { day = null; hour = null }, { Text("Nessuna") })
        }
        if (day != null) {
            Text("Ora", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(hour == null, { hour = null }, { Text("Tutto il giorno") })
                DayPart.entries.forEach { FilterChip(hour == it.usual, { hour = it.usual }, { Text("${it.title}, ${Format.time(it.usual)}") }) }
                val other = hour != null && DayPart.entries.none { it.usual == hour }
                FilterChip(other, { clock = true }, { Text(if (other) Format.time(hour!!) else "Altra ora") })
            }
        }
    }
    if (calendar) DateDialog(day ?: today, { calendar = false }) { day = it; calendar = false }
    if (clock) TimeDialog(hour ?: LocalTime.of(9, 0), { clock = false }) { hour = it; clock = false }
}

/** Promemoria: scelte veloci, oppure data e ora. */
@Composable
fun ReminderDialog(current: LocalDateTime?, due: LocalDate?, now: LocalDateTime, onDismiss: () -> Unit, onSave: (LocalDateTime?) -> Unit) {
    var calendar by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf<LocalDate?>(null) }
    val today = now.toLocalDate()
    val quick = buildList {
        add("Tra 1 ora" to now.plusHours(1).withSecond(0).withNano(0))
        if (now.hour < 17) add("Stasera, 18:00" to today.atTime(18, 0))
        add("Domani, 9:00" to today.plusDays(1).atTime(9, 0))
        add("Lunedì, 9:00" to nextMonday(today).atTime(9, 0))
        if (due != null && due > today.plusDays(1)) add("Il giorno della scadenza, 9:00" to due.atTime(9, 0))
    }.distinctBy { it.second }
    ShelfDialog("Promemoria", onDismiss) {
        Column(Modifier.fillMaxWidth()) {
            quick.forEach { (label, value) -> TextButton({ onSave(value) }) { Text(label) } }
            TextButton({ calendar = true }) { Text("Scegli data e ora") }
            if (current != null) TextButton({ onSave(null) }) { Text("Togli il promemoria", color = MaterialTheme.colorScheme.error) }
        }
    }
    if (calendar) DateDialog(current?.toLocalDate() ?: due ?: today, { calendar = false }) { date = it; calendar = false }
    date?.let { day -> TimeDialog(current?.toLocalTime() ?: LocalTime.of(9, 0), { date = null }) { onSave(day.atTime(it)) } }
}

private val units = listOf(RepeatUnit.DAY to "Giorni", RepeatUnit.WEEK to "Settimane", RepeatUnit.MONTH to "Mesi", RepeatUnit.YEAR to "Anni")

@Composable
fun RecurrenceDialog(current: Recurrence?, onDismiss: () -> Unit, onSave: (Recurrence?) -> Unit) {
    var custom by remember { mutableStateOf(false) }
    if (!custom) {
        ShelfDialog("Ripeti", onDismiss) {
            Column(Modifier.fillMaxWidth()) {
                listOf(
                    "Ogni giorno" to Recurrence(RepeatUnit.DAY),
                    "Nei giorni feriali" to Recurrence(RepeatUnit.WEEK, weekdays = Recurrence.WORKDAYS),
                    "Ogni settimana" to Recurrence(RepeatUnit.WEEK),
                    "Ogni mese" to Recurrence(RepeatUnit.MONTH),
                    "Ogni anno" to Recurrence(RepeatUnit.YEAR),
                ).forEach { (label, value) -> TextButton({ onSave(value) }) { Text(label) } }
                TextButton({ custom = true }) { Text("Personalizza") }
                if (current != null) TextButton({ onSave(null) }) { Text("Non ripetere", color = MaterialTheme.colorScheme.error) }
            }
        }
        return
    }
    var unit by remember { mutableStateOf(current?.unit ?: RepeatUnit.WEEK) }
    var every by remember { mutableStateOf((current?.interval ?: 1).toString()) }
    var days by remember { mutableStateOf(current?.weekdays.orEmpty()) }
    var fromCompletion by remember { mutableStateOf(current?.fromCompletion ?: false) }
    val interval = every.toIntOrNull()?.takeIf { it in 1..999 }
    ShelfDialog(
        "Ripetizione personalizzata", onDismiss, "Salva", interval != null,
        onConfirm = {
            onSave(Recurrence(unit, interval!!, if (unit == RepeatUnit.WEEK && !fromCompletion) days else emptySet(), fromCompletion = fromCompletion))
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Ogni")
            OutlinedTextField(
                every, { every = it.filter(Char::isDigit).take(3) }, Modifier.width(88.dp), singleLine = true, isError = interval == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            units.forEach { (value, label) -> FilterChip(unit == value, { unit = value }, { Text(label) }) }
        }
        if (unit == RepeatUnit.WEEK && !fromCompletion) {
            Text("Nei giorni", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Recurrence.DAY_NAMES.forEachIndexed { i, name ->
                    val day = i + 1
                    FilterChip(day in days, { days = if (day in days) days - day else days + day }, { Text(name) })
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Conta da quando la completo", Modifier.weight(1f))
            Switch(fromCompletion, { fromCompletion = it })
        }
    }
}
