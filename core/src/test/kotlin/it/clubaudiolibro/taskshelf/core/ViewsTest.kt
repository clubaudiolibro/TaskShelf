package it.clubaudiolibro.taskshelf.core

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ViewsTest {
    private val today = LocalDate.of(2026, 3, 4) // mercoledì
    private fun task(id: String, due: LocalDate? = null, list: String = "l", position: Int = 0) =
        Task(id, list, "Attività $id", dueDate = due, position = position)

    private val data = Dataset(
        folders = listOf(Folder("f", "Casa")),
        lists = listOf(TaskList("l", "Fare", folderId = "f"), TaskList("m", "Comprare", position = 1)),
        tasks = listOf(
            task("ritardo", today.minusDays(1)), task("oggi", today).copy(dueTime = LocalTime.of(15, 0)),
            task("domani", today.plusDays(1)), task("sabato", today.plusDays(3)), task("dopo", today.plusDays(30)),
            task("mio", position = -1).copy(myDay = today, starred = true), task("ieri").copy(myDay = today.minusDays(1)),
            task("fatta", today).copy(completedAt = 1), task("altra", list = "m").copy(note = "Latte fresco"),
        ),
        steps = listOf(Step("s", "oggi", "Passo", true)),
        tags = listOf(Tag("t", "urgente")),
        taskTags = listOf(TaskTag("altra", "t")),
    )

    @Test
    fun viste() {
        fun ids(view: String) = Views.open(data, view, today).map { it.id }
        assertEquals(listOf("oggi", "mio"), ids(Views.MY_DAY))
        assertEquals(listOf("mio"), ids(Views.STARRED))
        assertEquals(listOf("ritardo", "oggi", "domani", "sabato", "dopo"), ids(Views.PLANNED))
        assertEquals(listOf("altra"), ids(Views.tag("t")))
        assertEquals(listOf("mio", "ieri"), ids(Views.list("l")).takeLast(2))
        assertEquals("altra", ids(Views.ALL).last())
        assertEquals(listOf("fatta"), Views.completed(data, Views.list("l"), today).map { it.id })
        val groups = Views.groups(Views.open(data, Views.ALL, today), today)
        assertEquals(listOf("In ritardo", "Oggi", "Prossimi giorni", "Senza data"), groups.keys.map { it.title })
        // a mezzanotte si svuota: domani resta solo quello che scade domani
        assertEquals(listOf("domani"), Views.open(data, Views.MY_DAY, today.plusDays(1)).map { it.id })
    }

    @Test
    fun `suggerimenti senza doppioni`() {
        val all = Views.suggestions(data, today, Long.MAX_VALUE)
        assertEquals(listOf("ritardo"), all[0].second.map { it.id })
        assertEquals(listOf("ieri"), all[1].second.map { it.id })
        val ids = all.flatMap { it.second }.map { it.id }
        assertEquals(ids.distinct(), ids)
        assertTrue("mio" !in ids && "oggi" !in ids && "fatta" !in ids)
    }

    @Test
    fun ricerca() {
        assertEquals(listOf("altra"), Views.search(data, "FRESCO latte").map { it.id })
        assertEquals(listOf("altra"), Views.search(data, "urgente").map { it.id })
        assertEquals(listOf("oggi"), Views.search(data, "passo").map { it.id })
        assertEquals(emptyList(), Views.search(data, "  "))
    }

    @Test
    fun `una giornata con fasce e ripetizioni`() {
        val tasks = listOf(
            task("w", today).copy(recurrence = Recurrence(RepeatUnit.WEEK), dueTime = LocalTime.of(18, 0)),
            task("avviso", today.plusDays(9)).copy(reminderAt = today.atTime(12, 59)),
            task("mio").copy(myDay = today), task("vecchio").copy(myDay = today.minusDays(7)),
        )
        val days = Views.days(data.copy(tasks = tasks), today.minusDays(10), today.plusDays(14), today)
        assertEquals(listOf("mio" to null, "avviso" to DayPart.MORNING, "w" to DayPart.EVENING), days.getValue(today).map { it.task.id to it.part })
        assertEquals(setOf(today, today.plusDays(7), today.plusDays(9), today.plusDays(14)), days.keys)
        assertEquals(true, days.getValue(today.plusDays(7)).single().preview)
    }

    @Test
    fun `eventi di Google Calendar`() {
        val events = CalendarRules.events(data, ZoneId.of("Europe/Rome"))
        assertEquals(6, events.size)
        assertTrue(events.keys.all { id -> id.length >= 5 && id.all { it in '0'..'9' || it in 'a'..'v' } })
        val timed = events.getValue(CalendarRules.eventId("oggi")).toString()
        assertTrue("2026-03-04T15:00:00" in timed && "2026-03-04T15:30:00" in timed && "Europe/Rome" in timed && "☑ Passo" in timed)
        assertTrue("✓ " in events.getValue(CalendarRules.eventId("fatta")).toString())
    }

    @Test
    fun `regole di ripetizione per Google`() {
        assertEquals("RRULE:FREQ=WEEKLY;INTERVAL=2;WKST=MO;BYDAY=MO,TH", CalendarRules.rule(Recurrence(RepeatUnit.WEEK, 2, setOf(4, 1))))
        assertEquals("RRULE:FREQ=MONTHLY;INTERVAL=1;BYMONTHDAY=28,29,30;BYSETPOS=-1", CalendarRules.rule(Recurrence(RepeatUnit.MONTH, monthDay = 30)))
        assertEquals(null, CalendarRules.rule(Recurrence(RepeatUnit.DAY, fromCompletion = true)))
    }

    @Test
    fun backup() {
        assertEquals(data, Backup.decode(Backup.encode(data, 1)))
        assertFailsWith<BackupException> { Backup.decode("{}") }
        assertFailsWith<BackupException> { Backup.decode(Backup.encode(data.copy(lists = emptyList()), 1)) }
        assertFailsWith<BackupException> { Backup.decode(Backup.encode(data, 1).replace("\"TaskShelf\"", "\"Altro\"")) }
    }
}
