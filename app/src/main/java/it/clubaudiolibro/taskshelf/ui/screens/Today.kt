package it.clubaudiolibro.taskshelf.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import it.clubaudiolibro.taskshelf.AppViewModel
import it.clubaudiolibro.taskshelf.core.Dataset
import it.clubaudiolibro.taskshelf.core.DayEntry
import it.clubaudiolibro.taskshelf.core.Format
import it.clubaudiolibro.taskshelf.core.Views
import it.clubaudiolibro.taskshelf.ui.Routes
import it.clubaudiolibro.taskshelf.ui.components.DayBands
import it.clubaudiolibro.taskshelf.ui.components.EmptyNote
import it.clubaudiolibro.taskshelf.ui.components.Pill
import it.clubaudiolibro.taskshelf.ui.components.ScreenTitle
import it.clubaudiolibro.taskshelf.ui.components.SectionTitle
import it.clubaudiolibro.taskshelf.ui.components.SwipeRow
import it.clubaudiolibro.taskshelf.ui.components.TaskLine
import it.clubaudiolibro.taskshelf.ui.components.taskMeta
import it.clubaudiolibro.taskshelf.ui.theme.Paper
import it.clubaudiolibro.taskshelf.ui.theme.Shelf
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private const val MIDDLE = 2_000

/** Il giorno scelto, diviso in mattina, pomeriggio e sera. */
@Composable
fun TodayScreen(model: AppViewModel, data: Dataset, today: LocalDate, day: LocalDate, onDay: (LocalDate) -> Unit, open: (String) -> Unit) {
    val entries = remember(data, day, today) { Views.day(data, day, today) }
    val suggestions = remember(data, today) { Views.suggestions(data, today, System.currentTimeMillis()).sumOf { it.second.size } }
    var suggesting by remember { mutableStateOf(false) }
    val left = entries.count { !it.task.done }

    Column(Modifier.fillMaxSize()) {
        ScreenTitle(Format.header(day)) {
            val month = if (day.withDayOfMonth(1) == today.withDayOfMonth(1)) "" else Format.monthTitle(day, today) + ", "
            Text("$month$left da fare", Modifier.padding(end = 12.dp), style = Shelf.time.copy(fontWeight = FontWeight.SemiBold), color = Shelf.colors.page.muted)
        }
        WeekStrip(day, today, onDay)
        FillColumn(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val loose = entries.filter { it.time == null }
            Column {
                if (day == today && suggestions > 0 || day != today) Row(
                    Modifier.padding(start = Shelf.margin, end = Shelf.margin, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (day == today) Pill(if (suggestions == 1) "1 suggerimento" else "$suggestions suggerimenti", false) { suggesting = true }
                    else Pill("Torna a oggi", false) { onDay(today) }
                }
                if (loose.isNotEmpty()) {
                    Text("Senza orario", Modifier.padding(start = Shelf.margin, bottom = 4.dp), style = Shelf.group)
                    loose.forEach { entry -> androidx.compose.runtime.key(entry.task.id, entry.preview) { DayRow(model, data, today, entry, Shelf.colors.page, false, open) } }
                    Box(Modifier.padding(bottom = 10.dp))
                }
            }
            DayBands(entries, compact = false) { entry, paper -> DayRow(model, data, today, entry, paper, true, open) }
        }
    }
    if (suggesting) Suggestions(model, data, today) { suggesting = false }
}

/** Una riga del giorno, uguale in Oggi e nel Calendario. */
@Composable
fun DayRow(model: AppViewModel, data: Dataset, today: LocalDate, entry: DayEntry, paper: Paper, timed: Boolean, open: (String) -> Unit) {
    val task = entry.task
    val line = @Composable {
        TaskLine(
            task, paper, taskMeta(data, task, today, showList = true, showDue = false),
            onOpen = { open(Routes.task(task.id)) }, onDone = { model.toggleDone(task) },
            onStar = { model.edit(task) { it.copy(starred = !it.starred) } },
            modifier = Modifier.background(paper.back).padding(start = if (timed) Shelf.margin else 12.dp, end = 12.dp),
            time = if (timed) entry.time?.let(Format::time).orEmpty() else null, preview = entry.preview,
        )
    }
    if (entry.preview) line() else SwipeRow({ model.toggleMyDay(task) }, { model.delete(listOf(task)) }) { line() }
}

@Composable
private fun WeekStrip(day: LocalDate, today: LocalDate, onDay: (LocalDate) -> Unit) {
    fun monday(date: LocalDate) = date.minusDays((date.dayOfWeek.value - 1).toLong())
    val base = remember { monday(today) }
    fun page(date: LocalDate) = MIDDLE + ChronoUnit.WEEKS.between(base, monday(date)).toInt()
    val pager = rememberPagerState(page(day)) { MIDDLE * 2 }
    LaunchedEffect(day) { if (pager.currentPage != page(day)) pager.animateScrollToPage(page(day)) }
    val colors = Shelf.colors
    HorizontalPager(pager, Modifier.fillMaxWidth()) { index ->
        val first = base.plusWeeks((index - MIDDLE).toLong())
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
            repeat(7) { i ->
                val date = first.plusDays(i.toLong())
                val on = date == day
                val ink = when { on -> colors.page.back; date == today -> colors.accent; else -> colors.page.ink }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(if (on) colors.accent else Color.Transparent)
                        .selectable(on) { onDay(date) }.semantics { contentDescription = Format.fullDay(date) }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(Format.weekday(date), Modifier.clearAndSetSemantics { }, style = Shelf.nav, color = ink)
                    Text("${date.dayOfMonth}", Modifier.clearAndSetSemantics { }, style = Shelf.bandRow.copy(fontWeight = if (date == today && !on) FontWeight.Black else FontWeight.ExtraBold), color = ink)
                }
            }
        }
    }
}

/** Una colonna che scorre: se avanza spazio lo divide tra tutti i figli tranne il primo. */
@Composable
private fun FillColumn(modifier: Modifier, content: @Composable () -> Unit) {
    // l'altezza visibile arriva da qui: dentro uno scorrimento il minimo è già quello dello schermo
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val wanted = constraints.minHeight
        Layout(content, Modifier.fillMaxWidth()) { measurables, limits ->
            val heights = measurables.map { it.maxIntrinsicHeight(limits.maxWidth) }
            val share = ((wanted - heights.sum()) / (measurables.size - 1).coerceAtLeast(1)).coerceAtLeast(0)
            val placed = measurables.mapIndexed { i, m ->
                val min = if (i == 0) 0 else heights[i] + share
                m.measure(Constraints(limits.maxWidth, limits.maxWidth, min, Constraints.Infinity))
            }
            layout(limits.maxWidth, placed.sumOf { it.height }) {
                var y = 0
                placed.forEach { it.place(0, y); y += it.height }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Suggestions(model: AppViewModel, data: Dataset, today: LocalDate, onDismiss: () -> Unit) {
    val groups = Views.suggestions(data, today, System.currentTimeMillis())
    ModalBottomSheet(onDismiss) {
        LazyColumn(contentPadding = PaddingValues(start = Shelf.margin, end = 12.dp, bottom = 24.dp)) {
            item { Text("Suggerimenti per oggi", style = Shelf.band) }
            if (groups.isEmpty()) item { EmptyNote("Nessun suggerimento per ora.") }
            groups.forEach { (name, tasks) ->
                item(name) { SectionTitle(name) }
                items(tasks, { it.id }) { task ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(task.title, style = Shelf.row)
                            Text(taskMeta(data, task, today, showList = true, showDue = true), style = Shelf.detail, color = Shelf.colors.page.muted)
                        }
                        IconButton({ model.toggleMyDay(task) }) { Icon(Icons.Rounded.Add, "Aggiungi ${task.title} a oggi") }
                    }
                }
            }
        }
    }
}
