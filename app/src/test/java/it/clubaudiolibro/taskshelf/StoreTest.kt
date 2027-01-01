package it.clubaudiolibro.taskshelf

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import it.clubaudiolibro.taskshelf.core.*
import it.clubaudiolibro.taskshelf.data.CalendarGoneException
import it.clubaudiolibro.taskshelf.data.CalendarRemote
import it.clubaudiolibro.taskshelf.data.CalendarSync
import it.clubaudiolibro.taskshelf.data.ShelfDatabase
import it.clubaudiolibro.taskshelf.data.Store
import it.clubaudiolibro.taskshelf.reminders.ReminderReceiver
import it.clubaudiolibro.taskshelf.reminders.Reminders
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Il database vero (SQLite), con dati inventati. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class StoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: ShelfDatabase
    private lateinit var store: Store
    private val today = LocalDate.now()

    @Before
    fun open() = runBlocking {
        db = memoryDatabase()
        store = Store(db)
        Store.use(store)
        store.prepare()
    }

    @After
    fun close() {
        Store.use(null)
        db.close()
    }

    @Test
    fun `liste di partenza una volta sola`() = runBlocking {
        store.removeList(store.load().lists.first().id)
        store.prepare()
        assertEquals(listOf("Cose da comprare", "Luoghi da visitare"), store.load().lists.map { it.name })
        assertNotNull(store.addTask(Views.MY_DAY, "Prova", today))
    }

    @Test
    fun `backup e ripristino di tutto`() = runBlocking {
        val data = sample(today).let { it.copy(settings = it.settings.copy(viewSort = mapOf(Views.ALL to SortMode.NAME), calendarId = "c")) }
        store.replaceAll(data)
        val back = store.load()
        assertEquals(data.tasks.toSet(), back.tasks.toSet())
        assertEquals(data.copy(tasks = emptyList()), back.copy(tasks = emptyList()))
        store.replaceAll(Backup.decode(Backup.encode(back, 1)))
        assertEquals(back.tasks.toSet(), store.load().tasks.toSet())
        store.replaceAll(sample(today))
        assertEquals("c", store.load().settings.calendarId)
    }

    @Test
    fun `completare una ripetizione e annullare`() = runBlocking {
        store.replaceAll(sample(today))
        store.setDone("a8", true)
        val next = store.load().task(store.load().task("a8")!!.nextId)!!
        assertEquals(today.minusDays(2).plusYears(1), next.dueDate)
        store.setDone("a8", false)
        assertNull(store.load().task(next.id))
        assertNotNull(store.load().task("a8")!!.recurrence)
    }

    @Test
    fun `eliminare e annullare riporta anche sottoattivita ed etichette`() = runBlocking {
        store.replaceAll(sample(today))
        val before = store.load()
        val removed = store.removeTasks(listOf("a7"))
        assertTrue(store.load().stepsOf("a7").isEmpty())
        store.putBack(removed)
        val after = store.load()
        assertEquals(before.stepsOf("a7"), after.stepsOf("a7"))
        assertEquals(before.tagsOf("a7"), after.tagsOf("a7"))
    }

    @Test
    fun `togliere la scadenza toglie ora e ripetizione`() = runBlocking {
        val task = store.addTask(Views.ALL, " Prova ", today) { it.copy(dueDate = LocalDate.of(2027, 1, 31), recurrence = Recurrence(RepeatUnit.MONTH)) }
        assertEquals("Prova", task.title)
        store.editTask(task.id) { it.copy(dueDate = LocalDate.of(2027, 1, 30)) }
        assertEquals(30, store.load().task(task.id)!!.recurrence!!.monthDay)
        store.editTask(task.id) { it.copy(dueDate = null) }
        assertNull(store.load().task(task.id)!!.recurrence)
    }

    @Test
    fun `eliminare una cartella tiene le liste`() = runBlocking {
        store.replaceAll(sample(today))
        store.removeFolder("casa")
        assertEquals(3, store.load().lists.count { it.folderId == null })
    }

    @Test
    fun `promemoria, rimanda e completa`() = runBlocking {
        shadowOf(context as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        Reminders.createChannel(context)
        val now = LocalDateTime.now().withNano(0)
        val task = store.addTask(Views.ALL, "Avviso", today) { it.copy(reminderAt = now.minusMinutes(1)) }
        val later = store.addTask(Views.ALL, "Dopo", today) { it.copy(reminderAt = now.plusDays(3)) }
        val manager = context.getSystemService(NotificationManager::class.java)
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        fun wakeups() = alarms.scheduledAlarms.filter { it.type == AlarmManager.RTC_WAKEUP }.map { it.triggerAtMs }
        fun millis(at: LocalDateTime) = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        Reminders.refresh(context)
        assertEquals(listOf(task.id), manager.activeNotifications.map { it.tag })
        assertEquals(listOf("Completa", "Tra 1 ora", "Domani"), manager.activeNotifications.single().notification.actions.map { it.title.toString() })
        assertEquals(listOf(millis(later.reminderAt!!)), wakeups())
        // una seconda volta non la ripete
        assertTrue(store.takeDueReminders(LocalDateTime.now()).isEmpty())

        ReminderReceiver.handle(context, ReminderReceiver.LATER, task.id)
        assertTrue(manager.activeNotifications.isEmpty())
        val until = store.load().task(task.id)!!.nextReminder!!
        assertTrue(until > now.plusMinutes(58) && until <= now.plusHours(1))
        assertEquals(listOf(millis(until)), wakeups())

        ReminderReceiver.handle(context, ReminderReceiver.TOMORROW, task.id)
        assertEquals(now.minusMinutes(1).toLocalTime(), store.load().task(task.id)!!.nextReminder!!.toLocalTime())
        ReminderReceiver.handle(context, ReminderReceiver.COMPLETE, task.id)
        assertTrue(store.load().task(task.id)!!.done)
        assertEquals(listOf(millis(later.reminderAt!!)), wakeups())
    }

    private class FakeCalendar : CalendarRemote {
        val events = mutableMapOf<String, JsonObject>()
        var writes = 0
        var gone = false
        override suspend fun create(name: String, zone: String) = "cal"
        override suspend fun exists(calendar: String) = !gone
        override suspend fun put(calendar: String, id: String, event: JsonObject) {
            if (gone) throw CalendarGoneException()
            events[id] = event; writes++
        }
        override suspend fun delete(calendar: String, id: String) { events.remove(id); writes++ }
        override suspend fun ids(calendar: String) = events.keys.toList()
    }

    @Test
    fun `il calendario segue le attivita e scrive solo le differenze`() = runBlocking {
        val remote = FakeCalendar()
        val sync = CalendarSync(context, store) { remote }
        store.replaceAll(sample(today).copy(settings = Settings(calendarId = "cal")))
        remote.events["vecchio"] = JsonObject(emptyMap())
        sync.sync(remote)
        assertEquals(store.load().tasks.count { it.dueDate != null }, remote.events.size)
        val first = remote.writes
        sync.sync(remote)
        assertEquals(first, remote.writes)
        store.editTask("a2") { it.copy(title = "Nuovo titolo") }
        store.editTask("a3") { it.copy(dueDate = null) }
        store.removeTasks(listOf("a4"))
        sync.sync(remote)
        assertEquals(first + 3, remote.writes)
        assertTrue("Nuovo titolo" in remote.events.getValue(CalendarRules.eventId("a2")).toString())
        assertNull(remote.events[CalendarRules.eventId("a4")])
    }

    @Test
    fun `sottoattivita su due livelli`() = runBlocking {
        store.replaceAll(sample(today))
        suspend fun titles() = store.load().stepsOf("a7").map { it.title }
        store.addStep("a7", "Cercare il fotografo", "s1")
        assertEquals(3, titles().size)
        suspend fun levels(n: Int) = store.load().list("fare")!!.let { store.putList(it.copy(stepLevels = n)) }
        levels(2)
        assertEquals(listOf("Fare le fototessere", "Cercare il fotografo"), titles().take(2))
        // aggiungerne una riapre il nodo, che era fatto
        assertTrue(store.load().steps.first { it.id == "s1" }.let { !it.done && it.expanded })
        levels(0)
        assertTrue(titles().isEmpty())
        levels(2)
        assertEquals(4, titles().size)

        val child = store.load().steps.first { it.parentId == "s1" }.id
        suspend fun done(id: String) = store.load().steps.first { it.id == id }.done
        store.setStepDone("s1", true)
        assertTrue(done(child))
        store.setStepDone(child, false)
        assertTrue(!done("s1"))

        // un nodo che contiene qualcosa non entra in un altro
        store.moveStep("s1", "s2")
        assertNull(store.load().steps.first { it.id == "s1" }.parentId)
        store.moveStep("s3", "s1")
        assertEquals(listOf("s1", child, "s3", "s2"), store.load().stepsOf("a7").map { it.id })
        store.moveStep(child, null)
        assertEquals(listOf("s1", "s3", "s2", child), store.load().stepsOf("a7").map { it.id })
        assertEquals(store.load().steps.toSet(), Backup.decode(Backup.encode(store.load(), 1)).steps.toSet())

        store.promoteStep("s1")
        val task = store.load().tasks.single { it.title == "Fare le fototessere" }
        assertEquals(listOf("s3"), store.load().stepsOf(task.id).map { it.id })
        store.moveStep(child, "s2")
        store.removeStep("s2")
        assertTrue(store.load().allStepsOf("a7").isEmpty())
    }

    @Test
    fun `aggiornare dalla versione installata tiene i dati`() = runBlocking {
        val name = "vecchio.db"
        val file = context.getDatabasePath(name).apply { parentFile!!.mkdirs(); delete() }
        val schema = Json.parseToJsonElement(File("schemas/it.clubaudiolibro.taskshelf.data.ShelfDatabase/1.json").readText()).jsonObject.getValue("database").jsonObject
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            schema.getValue("entities").jsonArray.map { it.jsonObject }.forEach { e ->
                val table = e.getValue("tableName").jsonPrimitive.content
                fun sql(o: JsonObject) = old.execSQL(o.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                sql(e)
                e["indices"]?.jsonArray?.forEach { sql(it.jsonObject) }
            }
            schema.getValue("setupQueries").jsonArray.forEach { old.execSQL(it.jsonPrimitive.content) }
            old.execSQL("INSERT INTO lists (id, name, color, icon, position, sort) VALUES ('l', 'Lista', 0, 'list', 0, 'DAY')")
            old.execSQL("INSERT INTO tasks (id, listId, title, note, starred, priority, reminderShown, createdAt, position) VALUES ('t', 'l', 'Attività', '', 1, 'NONE', 0, 5, 0)")
            old.execSQL("INSERT INTO steps (id, taskId, title, done, position) VALUES ('s', 't', 'Passo', 1, 0)")
            old.version = 1
        }
        val now = ShelfDatabase.open(context, name)
        val data = Store(now).load()
        now.close()
        assertEquals(listOf(TaskList("l", "Lista")), data.lists)
        assertEquals(listOf(Task("t", "l", "Attività", starred = true, createdAt = 5)), data.tasks)
        assertEquals(listOf(Step("s", "t", "Passo", true)), data.stepsOf("t"))
    }
}
