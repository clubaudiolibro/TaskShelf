package it.clubaudiolibro.taskshelf.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlinx.serialization.Serializable

enum class RepeatUnit { DAY, WEEK, MONTH, YEAR }

@Serializable
data class Recurrence(
    val unit: RepeatUnit,
    val interval: Int = 1,
    /** Solo per le settimane: 1 = lunedì … 7 = domenica. Vuoto: lo stesso giorno della scadenza. */
    val weekdays: Set<Int> = emptySet(),
    /** Il giorno del mese voluto: chi scade il 31 torna al 31 anche dopo febbraio. */
    val monthDay: Int? = null,
    /** Conta da quando la si completa e non dalla scadenza. */
    val fromCompletion: Boolean = false,
) {
    private fun step(from: LocalDate): LocalDate {
        val every = interval.coerceAtLeast(1).toLong()
        return when (unit) {
            RepeatUnit.DAY -> from.plusDays(every)
            RepeatUnit.WEEK -> {
                val days = weekdays.sorted()
                if (days.isEmpty()) return from.plusWeeks(every)
                val later = days.firstOrNull { it > from.dayOfWeek.value }
                if (later != null) from.with(DayOfWeek.of(later))
                else from.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(every).with(DayOfWeek.of(days.first()))
            }
            RepeatUnit.MONTH -> onAnchor(from.plusMonths(every), from)
            RepeatUnit.YEAR -> onAnchor(from.plusYears(every), from)
        }
    }

    private fun onAnchor(date: LocalDate, from: LocalDate): LocalDate =
        date.withDayOfMonth((monthDay ?: from.dayOfMonth).coerceAtMost(date.lengthOfMonth()))

    /** La scadenza dopo [due], saltando quelle già passate a [today]. */
    fun next(due: LocalDate, today: LocalDate): LocalDate {
        if (fromCompletion) return copy(monthDay = null).step(today)
        val after = maxOf(due, today)
        var date = step(due)
        while (date <= after) date = step(date)
        return date
    }

    /** Le scadenze future previste tra [from] e [to], per il calendario. */
    fun occurrences(due: LocalDate, from: LocalDate, to: LocalDate): List<LocalDate> {
        if (fromCompletion) return emptyList()
        return generateSequence(step(due)) { step(it) }.takeWhile { it <= to }.filter { it >= from }.toList()
    }

    /** La prima scadenza a partire da [day] quando l'attività non ne ha ancora una. */
    fun first(day: LocalDate): LocalDate =
        if (unit != RepeatUnit.WEEK || weekdays.isEmpty()) day
        else generateSequence(day) { it.plusDays(1) }.first { it.dayOfWeek.value in weekdays }

    fun anchoredTo(due: LocalDate): Recurrence =
        copy(monthDay = if (unit == RepeatUnit.MONTH || unit == RepeatUnit.YEAR) due.dayOfMonth else null)

    fun describe(): String {
        val base = when (unit) {
            RepeatUnit.DAY -> if (interval == 1) "Ogni giorno" else "Ogni $interval giorni"
            RepeatUnit.WEEK -> if (interval == 1) "Ogni settimana" else "Ogni $interval settimane"
            RepeatUnit.MONTH -> if (interval == 1) "Ogni mese" else "Ogni $interval mesi"
            RepeatUnit.YEAR -> if (interval == 1) "Ogni anno" else "Ogni $interval anni"
        }
        val days = when {
            unit != RepeatUnit.WEEK || weekdays.isEmpty() -> null
            interval == 1 && weekdays == WORKDAYS -> return "Nei giorni feriali" + tail()
            else -> weekdays.sorted().joinToString(", ") { DAY_NAMES[it - 1] }
        }
        return base + (days?.let { ": $it" } ?: "") + tail()
    }

    private fun tail() = if (fromCompletion) ", dal completamento" else ""

    companion object {
        val WORKDAYS = setOf(1, 2, 3, 4, 5)
        val DAY_NAMES = listOf("lun", "mar", "mer", "gio", "ven", "sab", "dom")
    }
}

/** Il risultato del completamento: l'attività fatta e, se si ripete, quella nuova. */
data class Completion(val done: Task, val next: Task?, val nextSteps: List<Step>, val nextTags: List<TaskTag>)

fun complete(data: Dataset, task: Task, now: Long, today: LocalDate): Completion {
    val due = task.dueDate
    val repeat = task.recurrence
    val done = task.copy(completedAt = now, snoozedUntil = null)
    if (repeat == null || due == null) return Completion(done, null, emptyList(), emptyList())
    val date = repeat.next(due, today)
    val shift = ChronoUnit.DAYS.between(due, date)
    val next = task.copy(
        id = newId(),
        dueDate = date,
        reminderAt = task.reminderAt?.plusDays(shift),
        snoozedUntil = null,
        reminderShown = false,
        // quando conta dal completamento il giorno del mese segue la nuova data
        recurrence = if (repeat.fromCompletion) repeat.anchoredTo(date) else repeat,
        myDay = null,
        createdAt = now,
        completedAt = null,
        nextId = null,
    )
    val steps = data.allStepsOf(task.id)
    val stepIds = steps.associate { it.id to newId() }
    return Completion(
        done.copy(nextId = next.id),
        next,
        steps.map { it.copy(id = stepIds.getValue(it.id), taskId = next.id, done = false, parentId = stepIds[it.parentId]) },
        data.tagsOf(task.id).map { TaskTag(next.id, it.id) },
    )
}
