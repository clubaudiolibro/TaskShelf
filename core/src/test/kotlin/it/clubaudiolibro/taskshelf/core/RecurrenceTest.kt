package it.clubaudiolibro.taskshelf.core

import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecurrenceTest {
    private fun d(s: String) = LocalDate.parse(s)
    private val early = d("2020-01-01")

    @Test
    fun `giorni e settimane`() {
        assertEquals(d("2026-03-04"), Recurrence(RepeatUnit.DAY, 3).next(d("2026-03-01"), early))
        assertEquals(d("2026-03-15"), Recurrence(RepeatUnit.WEEK, 2).next(d("2026-03-01"), early))
        // lun e gio, ogni 2 settimane: da lunedì 2 a giovedì 5, poi lunedì 16
        val r = Recurrence(RepeatUnit.WEEK, 2, setOf(1, 4))
        assertEquals(d("2026-03-05"), r.next(d("2026-03-02"), early))
        assertEquals(d("2026-03-16"), r.next(d("2026-03-05"), early))
        // feriali: dal venerdì al lunedì
        assertEquals(d("2026-03-09"), Recurrence(RepeatUnit.WEEK, 1, Recurrence.WORKDAYS).next(d("2026-03-06"), early))
    }

    @Test
    fun `il 31 torna al 31`() {
        val r = Recurrence(RepeatUnit.MONTH).anchoredTo(d("2026-01-31"))
        val feb = r.next(d("2026-01-31"), early)
        assertEquals(d("2026-02-28"), feb)
        assertEquals(d("2026-03-31"), r.next(feb, early))
        val leap = Recurrence(RepeatUnit.YEAR).anchoredTo(d("2028-02-29"))
        assertEquals(d("2029-02-28"), leap.next(d("2028-02-29"), early))
        assertEquals(d("2032-02-29"), leap.next(d("2031-02-28"), early))
    }

    @Test
    fun `salta quelle passate`() {
        assertEquals(d("2026-03-11"), Recurrence(RepeatUnit.DAY).next(d("2026-03-01"), d("2026-03-10")))
        assertEquals(d("2026-03-12"), Recurrence(RepeatUnit.DAY).next(d("2026-03-11"), d("2026-03-10")))
        assertEquals(d("2026-06-10"), Recurrence(RepeatUnit.MONTH, 3, fromCompletion = true).next(d("2026-01-01"), d("2026-03-10")))
    }

    @Test
    fun `completare crea la ripetizione`() {
        val task = Task(
            "a", "l", "Affitto", dueDate = d("2026-03-05"), reminderAt = LocalDateTime.parse("2026-03-04T09:00"),
            recurrence = Recurrence(RepeatUnit.MONTH, monthDay = 5), reminderShown = true, myDay = d("2026-03-05"),
        )
        val data = Dataset(
            lists = listOf(TaskList("l", "L")), tasks = listOf(task), steps = listOf(Step("s", "a", "Bonifico", true), Step("s2", "a", "Codice IBAN", true, parentId = "s")),
            tags = listOf(Tag("t", "casa")), taskTags = listOf(TaskTag("a", "t")),
        )
        val c = complete(data, task, 5, d("2026-03-05"))
        val next = c.next!!
        assertTrue(c.done.done)
        assertEquals(next.id, c.done.nextId)
        assertEquals(d("2026-04-05"), next.dueDate)
        assertEquals(LocalDateTime.parse("2026-04-04T09:00"), next.nextReminder)
        assertNull(next.myDay)
        // anche il livello nascosto dalla lista, agganciato alla copia del suo nodo
        assertEquals(listOf(false, false), c.nextSteps.map { it.done })
        assertEquals(listOf(null, c.nextSteps[0].id), c.nextSteps.map { it.parentId })
        assertEquals(listOf(TaskTag(next.id, "t")), c.nextTags)
        assertNull(complete(data, task.copy(recurrence = null), 5, early).next)
    }

    @Test
    fun descrizioni() {
        assertEquals("Ogni giorno", Recurrence(RepeatUnit.DAY).describe())
        assertEquals("Nei giorni feriali", Recurrence(RepeatUnit.WEEK, 1, Recurrence.WORKDAYS).describe())
        assertEquals("Ogni 2 settimane: lun, gio", Recurrence(RepeatUnit.WEEK, 2, setOf(4, 1)).describe())
        assertEquals("Ogni 3 mesi, dal completamento", Recurrence(RepeatUnit.MONTH, 3, fromCompletion = true).describe())
    }
}
