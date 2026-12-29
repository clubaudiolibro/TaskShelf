package it.clubaudiolibro.taskshelf

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import it.clubaudiolibro.taskshelf.core.*
import it.clubaudiolibro.taskshelf.data.ShelfDatabase
import java.time.LocalDate
import java.time.LocalTime

fun memoryDatabase(): ShelfDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), ShelfDatabase::class.java).allowMainThreadQueries().build()

/** Dati inventati. */
fun sample(today: LocalDate): Dataset {
    fun at(h: Int, m: Int = 0) = LocalTime.of(h, m)
    val now = System.currentTimeMillis()
    val tasks = listOf(
        Task("a1", "fare", "Innaffiare le piante", dueDate = today, dueTime = at(8, 30), completedAt = now),
        Task("a2", "fare", "Ritirare il pacco", dueDate = today, dueTime = at(11)),
        Task("a3", "fare", "Chiamare l'idraulico", dueDate = today, dueTime = at(17, 30), starred = true, priority = Priority.HIGH),
        Task("a4", "comprare", "Caffè in grani", dueDate = today, dueTime = at(19)),
        Task("a5", "luoghi", "Treni per Matera", myDay = today, reminderAt = today.atTime(21, 0), starred = true),
        Task("a6", "fare", "Disdire la palestra", dueDate = today),
        Task(
            "a7", "fare", "Rinnovare la carta d'identità", dueDate = today.plusDays(9), reminderAt = today.plusDays(8).atTime(18, 0), starred = true,
            priority = Priority.HIGH, note = "Servono la vecchia carta, due fototessere e 22 euro in contanti.",
        ),
        Task("a8", "fare", "Pagare il bollo auto", dueDate = today.minusDays(2), recurrence = Recurrence(RepeatUnit.YEAR)),
        Task("a9", "fare", "Prenotare il dentista", position = 1), Task("a10", "fare", "Riordinare la cantina", position = 2),
        Task("a11", "comprare", "Lampadine", position = 1), Task("a12", "comprare", "Detersivo per i piatti", position = 2),
        Task("a13", "fare", "Annaffiare", dueDate = today.minusDays(20), dueTime = at(9), recurrence = Recurrence(RepeatUnit.DAY, 6)),
    ).map { it.copy(createdAt = now) }
    return Dataset(
        folders = listOf(Folder("casa", "Casa")),
        lists = listOf(
            TaskList("fare", "Cose da fare", 0, "check"), TaskList("comprare", "Cose da comprare", 1, "cart", folderId = "casa", position = 1),
            TaskList("luoghi", "Luoghi da visitare", 2, "place", position = 2),
        ),
        tasks = tasks,
        steps = listOf(Step("s1", "a7", "Fare le fototessere", true), Step("s2", "a7", "Prenotare l'appuntamento in Comune", position = 1), Step("s3", "a7", "Portare la tessera sanitaria", position = 2)),
        tags = listOf(Tag("t", "documenti")), taskTags = listOf(TaskTag("a7", "t")),
        settings = Settings(defaultListId = "fare"),
    )
}
