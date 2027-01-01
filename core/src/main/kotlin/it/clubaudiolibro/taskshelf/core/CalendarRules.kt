package it.clubaudiolibro.taskshelf.core

import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Come le attività con una data diventano eventi del calendario "TaskShelf" di Google. */
object CalendarRules {
    private val DAYS = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")
    private const val MINUTES = 30L
    private val local = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

    /** Google accetta solo a-v e 0-9: l'evento di un'attività si ritrova sempre dal suo id. */
    fun eventId(taskId: String): String =
        "ts" + taskId.lowercase().filter { it in '0'..'9' || it in 'a'..'v' }

    fun events(data: Dataset, zone: ZoneId): Map<String, JsonObject> =
        data.tasks.filter { it.dueDate != null }.associate { eventId(it.id) to event(data, it, zone) }

    private fun event(data: Dataset, task: Task, zone: ZoneId) = buildJsonObject {
        val date = task.dueDate!!
        put("summary", (if (task.done) "✓ " else "") + task.title)
        put("description", description(data, task))
        put("status", "confirmed")
        put("transparency", "transparent")
        if (task.dueTime == null) {
            put("start", buildJsonObject { put("date", date.toString()) })
            put("end", buildJsonObject { put("date", date.plusDays(1).toString()) })
        } else {
            val start = date.atTime(task.dueTime)
            fun at(time: java.time.LocalDateTime) = buildJsonObject {
                put("dateTime", local.format(time)); put("timeZone", zone.id)
            }
            put("start", at(start))
            put("end", at(start.plusMinutes(MINUTES)))
        }
        // le ripetizioni future si vedono solo per quella ancora da fare: completandola nasce la successiva
        val rule = task.recurrence?.takeIf { !task.done }?.let { rule(it) }
        if (rule != null) put("recurrence", buildJsonArray { add(rule) })
        // i promemoria li dà già l'app
        put("reminders", buildJsonObject { put("useDefault", false); put("overrides", buildJsonArray { }) })
    }

    fun rule(r: Recurrence): String? {
        if (r.fromCompletion) return null
        val every = "INTERVAL=${r.interval.coerceAtLeast(1)}"
        return "RRULE:" + when (r.unit) {
            RepeatUnit.DAY -> "FREQ=DAILY;$every"
            RepeatUnit.WEEK -> "FREQ=WEEKLY;$every;WKST=MO" +
                if (r.weekdays.isEmpty()) "" else ";BYDAY=" + r.weekdays.sorted().joinToString(",") { DAYS[it - 1] }
            // nei mesi corti l'ultimo giorno, come nell'app
            RepeatUnit.MONTH -> "FREQ=MONTHLY;$every" + when (val day = r.monthDay) {
                null -> ""
                in 1..28 -> ";BYMONTHDAY=$day"
                else -> ";BYMONTHDAY=${(28..day).joinToString(",")};BYSETPOS=-1"
            }
            RepeatUnit.YEAR -> "FREQ=YEARLY;$every"
        }
    }

    private fun description(data: Dataset, task: Task): String = buildList {
        data.list(task.listId)?.let { add("Lista: ${it.name}") }
        val steps = data.stepsOf(task.id)
        if (steps.isNotEmpty()) add(steps.joinToString("\n") { (if (it.parentId != null) "    " else "") + (if (it.done) "☑ " else "☐ ") + it.title })
        if (task.note.isNotBlank()) add(task.note)
    }.joinToString("\n\n")
}
