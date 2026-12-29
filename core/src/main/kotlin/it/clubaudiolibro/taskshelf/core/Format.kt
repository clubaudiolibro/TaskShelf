package it.clubaudiolibro.taskshelf.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object Format {
    private val time = DateTimeFormatter.ofPattern("H:mm")
    private val short = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ITALIAN)
    private val withYear = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ITALIAN)
    private val full = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN)
    private val header = DateTimeFormatter.ofPattern("EEEE d", Locale.ITALIAN)
    private val monthOnly = DateTimeFormatter.ofPattern("LLLL", Locale.ITALIAN)
    private val month = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.ITALIAN)

    fun time(value: LocalTime): String = time.format(value)

    fun day(date: LocalDate, today: LocalDate): String = when {
        date == today -> "Oggi"
        date == today.plusDays(1) -> "Domani"
        date == today.minusDays(1) -> "Ieri"
        ChronoUnit.DAYS.between(today, date) in -180..180 -> short.format(date)
        else -> withYear.format(date)
    }.replaceFirstChar { it.uppercase() }

    fun fullDay(date: LocalDate): String = full.format(date).replaceFirstChar { it.uppercase() }
    /** Il titolo di un giorno: "Martedì 29". */
    fun header(date: LocalDate): String = header.format(date).replaceFirstChar { it.uppercase() }
    fun weekday(date: LocalDate): String = Recurrence.DAY_NAMES[date.dayOfWeek.value - 1]

    /** Il mese, con l'anno solo quando non è quello di oggi. */
    fun monthTitle(date: LocalDate, today: LocalDate): String =
        (if (date.year == today.year) monthOnly else month).format(date).replaceFirstChar { it.uppercase() }


    fun due(task: Task, today: LocalDate): String? =
        task.dueDate?.let { day(it, today) + (task.dueTime?.let { t -> ", ${time(t)}" } ?: "") }

    fun moment(value: LocalDateTime, today: LocalDate): String = "${day(value.toLocalDate(), today)}, ${time(value.toLocalTime())}"
}
