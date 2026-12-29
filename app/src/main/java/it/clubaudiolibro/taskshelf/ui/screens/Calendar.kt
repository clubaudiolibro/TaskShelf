package it.clubaudiolibro.taskshelf.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import it.clubaudiolibro.taskshelf.AppViewModel
import it.clubaudiolibro.taskshelf.core.Dataset
import it.clubaudiolibro.taskshelf.core.Format
import it.clubaudiolibro.taskshelf.core.Recurrence
import it.clubaudiolibro.taskshelf.core.Views
import it.clubaudiolibro.taskshelf.ui.components.DayBands
import it.clubaudiolibro.taskshelf.ui.components.EmptyNote
import it.clubaudiolibro.taskshelf.ui.components.ScreenTitle
import it.clubaudiolibro.taskshelf.ui.theme.Shelf
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

private const val MIDDLE = 600

/** Il mese con le attività di ogni giorno, e sotto quelle del giorno scelto. */
@Composable
fun CalendarScreen(model: AppViewModel, data: Dataset, today: LocalDate, selected: LocalDate, onDay: (LocalDate) -> Unit, open: (String) -> Unit) {
    val base = remember { today.withDayOfMonth(1) }
    fun page(date: LocalDate) = MIDDLE + ChronoUnit.MONTHS.between(base, date.withDayOfMonth(1)).toInt()
    fun month(page: Int): LocalDate = base.plusMonths((page - MIDDLE).toLong())
    val pager = rememberPagerState(page(selected)) { MIDDLE * 2 }
    val scope = rememberCoroutineScope()
    fun go(page: Int) { scope.launch { pager.animateScrollToPage(page) } }
    val entries = remember(data, selected, today) { Views.day(data, selected, today) }

    Column(Modifier.fillMaxSize()) {
        ScreenTitle(Format.monthTitle(month(pager.currentPage), today)) {
            if (selected != today || pager.currentPage != page(today)) TextButton({ onDay(today); go(page(today)) }) { Text("Oggi") }
            IconButton({ go(pager.currentPage - 1) }) { Icon(Icons.Rounded.ChevronLeft, "Mese precedente", Modifier.size(28.dp)) }
            IconButton({ go(pager.currentPage + 1) }) { Icon(Icons.Rounded.ChevronRight, "Mese successivo", Modifier.size(28.dp)) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                Recurrence.DAY_NAMES.forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = Shelf.detail.copy(fontWeight = FontWeight.SemiBold), color = Shelf.colors.page.muted)
                }
            }
            HorizontalPager(pager, Modifier.animateContentSize(), verticalAlignment = Alignment.Top) { Month(data, month(it), selected, today, onDay) }
            Text(Format.header(selected), Modifier.padding(start = Shelf.margin, top = 12.dp, bottom = 10.dp), style = Shelf.group)
            if (entries.isEmpty()) EmptyNote("Niente in programma. Tocca + per aggiungere un'attività in questo giorno.")
            entries.filter { it.time == null }.forEach { key(it.task.id, it.preview) { DayRow(model, data, today, it, Shelf.colors.page, false, open) } }
            DayBands(entries, compact = true) { entry, paper -> DayRow(model, data, today, entry, paper, true, open) }
        }
    }
}

@Composable
private fun Month(data: Dataset, first: LocalDate, selected: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit) {
    val colors = Shelf.colors
    val lead = first.dayOfWeek.value - 1
    val length = first.lengthOfMonth()
    val days = remember(data, first, today) { Views.days(data, first, first.plusDays(length - 1L), today) }
    Column(Modifier.padding(horizontal = 16.dp)) {
        repeat((lead + length + 6) / 7) { week ->
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
            Row {
                repeat(7) { column ->
                    val number = week * 7 + column - lead + 1
                    if (number !in 1..length) Spacer(Modifier.weight(1f)) else {
                        val day = first.withDayOfMonth(number)
                        val entries = days[day].orEmpty()
                        val on = day == selected
                        Column(
                            Modifier.weight(1f).height(68.dp).clip(RoundedCornerShape(14.dp)).background(if (on) colors.soft else Color.Transparent)
                                .selectable(on) { onPick(day) }.semantics { contentDescription = Format.fullDay(day) + ", attività: ${entries.size}" }
                                .padding(top = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                "$number", Modifier.clearAndSetSemantics { }, color = if (day == today) colors.accent else colors.page.ink,
                                style = Shelf.row.copy(fontWeight = if (day == today || on) FontWeight.Black else FontWeight.SemiBold),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                // una barretta per fascia, così anche nei giorni pieni si vedono tutte
                                entries.sortedBy { it.task.done }.distinctBy { it.part }.sortedBy { it.part?.ordinal ?: 3 }.forEach { entry ->
                                    val color = colors.bar(entry.part)
                                    Box(Modifier.width(34.dp).height(6.dp).background(if (entry.task.done) color.copy(alpha = 0.4f) else color, CircleShape))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
