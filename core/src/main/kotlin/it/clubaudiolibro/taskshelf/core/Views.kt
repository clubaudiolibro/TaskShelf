package it.clubaudiolibro.taskshelf.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** Le tre fasce della giornata; [usual] è l'ora proposta per i promemoria. */
enum class DayPart(val title: String, val usual: LocalTime) {
    MORNING("Mattina", LocalTime.of(9, 0)),
    AFTERNOON("Pomeriggio", LocalTime.of(15, 0)),
    EVENING("Sera", LocalTime.of(18, 0));

    companion object {
        fun of(time: LocalTime): DayPart = when {
            time.hour < 13 -> MORNING
            time.hour < 18 -> AFTERNOON
            else -> EVENING
        }
    }
}

/** Un'attività in un giorno preciso; [preview] è una ripetizione futura, che ancora non esiste. */
data class DayEntry(val task: Task, val time: LocalTime?, val preview: Boolean = false) {
    val part: DayPart? get() = time?.let(DayPart::of)
}

/** Le viste che non sono liste, più i prefissi per liste ed etichette. */
object Views {
    const val MY_DAY = "oggi"
    const val STARRED = "importanti"
    const val PLANNED = "pianificate"
    const val ALL = "tutte"
    const val COMPLETED = "completate"
    private const val LIST = "lista:"
    private const val TAG = "etichetta:"

    fun list(id: String) = LIST + id
    fun tag(id: String) = TAG + id
    fun listId(view: String): String? = view.takeIf { it.startsWith(LIST) }?.removePrefix(LIST)
    fun tagId(view: String): String? = view.takeIf { it.startsWith(TAG) }?.removePrefix(TAG)

    fun title(data: Dataset, view: String): String = when (view) {
        MY_DAY -> "Oggi"
        STARRED -> "Importanti"
        PLANNED -> "Pianificate"
        ALL -> "Tutte"
        COMPLETED -> "Completate"
        else -> data.list(listId(view))?.name ?: data.tags.find { it.id == tagId(view) }?.name ?: ""
    }

    fun exists(data: Dataset, view: String): Boolean = title(data, view).isNotEmpty()

    private fun matches(data: Dataset, view: String, today: LocalDate): (Task) -> Boolean {
        listId(view)?.let { id -> return { it.listId == id } }
        tagId(view)?.let { id ->
            val tagged = data.taskTags.filter { it.tagId == id }.map { it.taskId }.toSet()
            return { it.id in tagged }
        }
        return when (view) {
            MY_DAY -> { t -> inDay(t, today, today) }
            STARRED -> { t -> t.starred }
            PLANNED -> { t -> t.dueDate != null }
            ALL -> { _ -> true }
            COMPLETED -> { t -> t.done }
            else -> { _ -> false }
        }
    }

    /** Sta nel giorno se scade o avvisa allora; oggi anche se è stata aggiunta a "Il mio giorno". */
    fun inDay(task: Task, day: LocalDate, today: LocalDate): Boolean =
        task.dueDate == day || task.reminderAt?.toLocalDate() == day || (day == today && task.myDay == day)

    /** L'ora in quel giorno: quella della scadenza, altrimenti quella del promemoria. */
    fun timeOn(task: Task, day: LocalDate): LocalTime? =
        task.dueTime?.takeIf { task.dueDate == day } ?: task.reminderAt?.takeIf { it.toLocalDate() == day }?.toLocalTime()

    /** Tutto un giorno, fatte comprese, in ordine di orario. */
    fun day(data: Dataset, day: LocalDate, today: LocalDate): List<DayEntry> = days(data, day, day, today)[day].orEmpty()

    fun days(data: Dataset, from: LocalDate, to: LocalDate, today: LocalDate): Map<LocalDate, List<DayEntry>> {
        val found = mutableMapOf<LocalDate, MutableList<DayEntry>>()
        fun put(day: LocalDate, entry: DayEntry) { if (day in from..to) found.getOrPut(day) { mutableListOf() }.add(entry) }
        data.tasks.forEach { t ->
            setOfNotNull(t.dueDate, t.reminderAt?.toLocalDate(), t.myDay?.takeIf { it == today }).forEach { put(it, DayEntry(t, timeOn(t, it))) }
            if (!t.done && t.recurrence != null && t.dueDate != null) {
                // quelle passate non torneranno: completandola si salta alla prossima dopo oggi
                t.recurrence.occurrences(t.dueDate, maxOf(from, today.plusDays(1)), to).forEach { put(it, DayEntry(t, t.dueTime, preview = true)) }
            }
        }
        val order = compareBy<DayEntry, LocalTime?>(nullsFirst()) { it.time }.thenByDescending { it.task.priority }.thenBy { it.task.position }
        return found.mapValues { (_, v) -> v.sortedWith(order) }
    }

    fun sortOf(data: Dataset, view: String): SortMode =
        data.list(listId(view))?.sort ?: data.settings.viewSort[view] ?: SortMode.DAY

    fun open(data: Dataset, view: String, today: LocalDate): List<Task> =
        data.tasks.filter { !it.done }.filter(matches(data, view, today)).sortedWith(comparator(data, view))

    /** Quelle fatte, dalla più recente. */
    fun completed(data: Dataset, view: String, today: LocalDate): List<Task> =
        data.tasks.filter { it.done }.filter(matches(data, view, today)).sortedByDescending { it.completedAt }

    private fun comparator(data: Dataset, view: String): Comparator<Task> {
        // fuori da una lista l'ordine a mano segue prima quello delle liste
        val listOrder = data.lists.associate { it.id to it.position }
        val manual = compareBy<Task> { if (listId(view) == null) listOrder[it.listId] ?: 0 else 0 }
            .thenBy { it.position }.thenByDescending { it.createdAt }
        return when (sortOf(data, view)) {
            SortMode.DAY -> byDue.then(manual)
            SortMode.PRIORITY -> compareByDescending<Task> { it.priority }.then(byDue).then(manual)
            SortMode.STARRED -> compareByDescending<Task> { it.starred }.then(manual)
            SortMode.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { t: Task -> t.title }.then(manual)
            SortMode.CREATED -> compareByDescending { it.createdAt }
        }
    }

    val byDue: Comparator<Task> =
        compareBy<Task, LocalDate?>(nullsLast()) { it.dueDate }.thenBy(nullsFirst()) { it.dueTime }

    /** Le attività divise per giorno; i gruppi vuoti non compaiono. */
    enum class Group(val title: String) { LATE("In ritardo"), TODAY("Oggi"), NEXT("Prossimi giorni"), UNDATED("Senza data") }

    fun groups(tasks: List<Task>, today: LocalDate): Map<Group, List<Task>> = tasks.groupBy {
        val due = it.dueDate
        when {
            due == null -> Group.UNDATED
            due < today -> Group.LATE
            due == today -> Group.TODAY
            else -> Group.NEXT
        }
    }.toSortedMap()

    /** I suggerimenti per "Il mio giorno", per motivo. */
    fun suggestions(data: Dataset, today: LocalDate, now: Long): List<Pair<String, List<Task>>> {
        val left = data.tasks.filter { !it.done && !inDay(it, today, today) }.toMutableList()
        fun take(name: String, limit: Int = 50, test: (Task) -> Boolean): Pair<String, List<Task>> {
            val found = left.filter(test).sortedWith(byDue).take(limit)
            left.removeAll(found.toSet())
            return name to found
        }
        return listOf(
            take("In ritardo") { it.dueDate != null && it.dueDate < today },
            take("Rimaste dai giorni scorsi") { it.myDay != null && it.myDay < today },
            take("In arrivo") { it.dueDate != null && it.dueDate <= today.plusDays(2) },
            take("Importanti", 10) { it.starred || it.priority == Priority.HIGH },
            take("Aggiunte di recente", 10) { now - it.createdAt < 7 * 24 * 3_600_000L },
        ).filter { it.second.isNotEmpty() }
    }

    fun search(data: Dataset, query: String): List<Task> {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return data.tasks.filter { t ->
            val text = buildString {
                append(t.title).append('\n').append(t.note)
                data.stepsOf(t.id).forEach { append('\n').append(it.title) }
                data.tagsOf(t.id).forEach { append('\n').append(it.name) }
            }.lowercase()
            words.all { it in text }
        }.sortedWith(compareBy<Task> { it.done }.then(byDue).thenByDescending { it.createdAt })
    }
}
