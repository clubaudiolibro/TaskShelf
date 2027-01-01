package it.clubaudiolibro.taskshelf.data

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.room.withTransaction
import it.clubaudiolibro.taskshelf.core.Dataset
import it.clubaudiolibro.taskshelf.core.Folder
import it.clubaudiolibro.taskshelf.core.Settings
import it.clubaudiolibro.taskshelf.core.SortMode
import it.clubaudiolibro.taskshelf.core.Step
import it.clubaudiolibro.taskshelf.core.Tag
import it.clubaudiolibro.taskshelf.core.Task
import it.clubaudiolibro.taskshelf.core.TaskList
import it.clubaudiolibro.taskshelf.core.TaskTag
import it.clubaudiolibro.taskshelf.core.Views
import it.clubaudiolibro.taskshelf.core.complete
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Una o più attività con tutto ciò che contengono, per annullare un'eliminazione. */
data class Removed(val tasks: List<Task>, val steps: List<Step>, val tags: List<TaskTag>)

/** Tutte le letture e le modifiche passano da qui. [onChange] aggiorna promemoria, widget e calendario. */
class Store(private val db: ShelfDatabase, private val onChange: () -> Unit = {}) {
    private val dao = db.dao()
    // le modifiche si fanno in fila, nell'ordine in cui sono state chieste
    private val mutex = Mutex()

    fun observe(): Flow<Dataset> =
        db.invalidationTracker.createFlow("folders", "lists", "tasks", "steps", "tags", "task_tags", "settings")
            .conflate().map { load() }.distinctUntilChanged()

    suspend fun load(): Dataset = db.withTransaction { read() }

    private suspend fun read() = Dataset(
        dao.folders(), dao.lists(), dao.tasks(), dao.steps(), dao.tags(), dao.taskTags(), dao.settings() ?: Settings(),
    )

    private suspend fun <T> write(block: suspend ShelfDao.() -> T): T {
        val result = mutex.withLock { db.withTransaction { dao.block() } }
        onChange()
        return result
    }

    /** Alla prima apertura crea le liste di partenza. */
    suspend fun prepare() = mutex.withLock {
        db.withTransaction {
            if (dao.settings() == null) {
                val lists = listOf(
                    TaskList(name = "Cose da fare", color = 0, icon = "check", position = 0),
                    TaskList(name = "Cose da comprare", color = 1, icon = "cart", position = 1),
                    TaskList(name = "Luoghi da visitare", color = 2, icon = "place", position = 2),
                )
                dao.putLists(lists)
                dao.putSettings(Settings(defaultListId = lists.first().id))
            }
        }
    }

    // --- attività

    /** Aggiunge in cima alla lista; [view] mette da sé stella, giorno o etichetta. */
    suspend fun addTask(view: String, title: String, today: LocalDate, listId: String? = null, edit: (Task) -> Task = { it }): Task = write {
        val data = read()
        val list = data.list(listId) ?: data.list(Views.listId(view)) ?: data.defaultList
            ?: TaskList(name = "Cose da fare", icon = "check").also { putLists(listOf(it)) }
        val first = data.tasks.filter { it.listId == list.id }.minOfOrNull { it.position } ?: 0
        val task = edit(
            Task(
                listId = list.id, title = title.trim(), position = first - 1, createdAt = System.currentTimeMillis(),
                starred = view == Views.STARRED,
                myDay = today.takeIf { view == Views.MY_DAY },
            ),
        )
        putTasks(listOf(task))
        Views.tagId(view)?.let { putTaskTags(listOf(TaskTag(task.id, it))) }
        task
    }

    /** Cambia solo quello che serve partendo dalla riga attuale. */
    suspend fun editTask(id: String, edit: (Task) -> Task) = write {
        val old = task(id) ?: return@write
        var new = edit(old)
        if (new.dueDate == null) new = new.copy(dueTime = null, recurrence = null)
        if (new.dueDate != old.dueDate || new.recurrence != old.recurrence) {
            new = new.copy(recurrence = new.dueDate?.let { due -> new.recurrence?.anchoredTo(due) })
        }
        if (new.reminderAt != old.reminderAt) new = new.copy(reminderShown = false, snoozedUntil = null)
        if (new != old) putTasks(listOf(new))
    }

    suspend fun setDone(id: String, done: Boolean, now: Long = System.currentTimeMillis(), today: LocalDate = LocalDate.now()) = write {
        val data = read()
        val task = data.task(id) ?: return@write
        if (task.done == done) return@write
        if (done) {
            val result = complete(data, task, now, today)
            putTasks(listOfNotNull(result.done, result.next))
            putSteps(result.nextSteps)
            putTaskTags(result.nextTags)
        } else {
            // la ripetizione nata da questa sparisce, se non è già stata fatta
            val next = data.task(task.nextId)
            if (next != null && !next.done) deleteTask(next.id)
            putTasks(listOf(task.copy(completedAt = null, nextId = null, recurrence = task.recurrence.takeIf { next?.done != true })))
        }
    }

    suspend fun removeTasks(ids: Collection<String>): Removed = write {
        val data = read()
        val gone = ids.toSet()
        gone.forEach { deleteTask(it) }
        Removed(data.tasks.filter { it.id in gone }, data.steps.filter { it.taskId in gone }, data.taskTags.filter { it.taskId in gone })
    }

    suspend fun putBack(removed: Removed) = write {
        val data = read()
        val lists = data.lists.map { it.id }.toSet()
        val tags = data.tags.map { it.id }.toSet()
        val tasks = removed.tasks.filter { it.listId in lists }
        val ids = tasks.map { it.id }.toSet()
        putTasks(tasks)
        putSteps(removed.steps.filter { it.taskId in ids })
        putTaskTags(removed.tags.filter { it.taskId in ids && it.tagId in tags })
    }

    /** L'ordine a mano di una lista, dopo un trascinamento. */
    suspend fun orderTasks(ids: List<String>) = write {
        putTasks(ids.mapIndexedNotNull { i, id -> task(id)?.copy(position = i) })
    }

    // --- sottoattività

    /** In fondo alle altre; con [parentId] dentro quella sottoattività, che torna da fare. */
    suspend fun addStep(taskId: String, title: String, parentId: String? = null) = write {
        if (task(taskId) == null) return@write
        val all = steps().filter { it.taskId == taskId }
        val parent = all.find { it.id == parentId }
        if (parentId != null && parent?.parentId != null) return@write
        putSteps(listOfNotNull(
            Step(taskId = taskId, title = title.trim(), position = after(all, parent?.id), parentId = parent?.id),
            parent?.copy(done = false, expanded = true),
        ))
    }

    private fun after(all: List<Step>, parentId: String?) = (all.filter { it.parentId == parentId }.maxOfOrNull { it.position } ?: -1) + 1

    suspend fun editStep(id: String, edit: (Step) -> Step) = write {
        steps().find { it.id == id }?.let { putSteps(listOf(edit(it))) }
    }

    /** Spuntare un nodo spunta anche quelle dentro; se una torna da fare, torna da fare anche il nodo. */
    suspend fun setStepDone(id: String, done: Boolean) = write {
        val all = steps()
        val step = all.find { it.id == id } ?: return@write
        val linked = if (done) all.filter { it.parentId == id } else all.filter { it.id == step.parentId }
        putSteps((linked + step).map { it.copy(done = done) })
    }

    /** Dentro [parentId], o al primo livello con null. */
    suspend fun moveStep(id: String, parentId: String?) = write {
        val all = steps()
        val step = all.find { it.id == id } ?: return@write
        val parent = all.find { it.id == parentId }
        // solo due livelli: chi contiene qualcosa non può finire dentro un'altra
        if (parentId != null && (parent == null || parent.id == id || parent.taskId != step.taskId || parent.parentId != null || all.any { it.parentId == id })) return@write
        putSteps(listOfNotNull(
            step.copy(parentId = parentId, position = after(all.filter { it.taskId == step.taskId }, parentId)),
            parent?.copy(expanded = true, done = parent.done && step.done),
        ))
    }

    suspend fun removeStep(id: String) = write { deleteStep(id) }

    /** La sottoattività diventa un'attività della stessa lista, con le sue dentro. */
    suspend fun promoteStep(id: String) {
        val data = load()
        val step = data.steps.find { it.id == id } ?: return
        val parent = data.task(step.taskId) ?: return
        val task = addTask(Views.list(parent.listId), step.title, LocalDate.now())
        write {
            putSteps(steps().filter { it.parentId == id }.map { it.copy(taskId = task.id, parentId = null) })
            deleteStep(id)
        }
    }

    // --- etichette

    suspend fun putTag(tag: Tag) = write { putTags(listOf(tag)) }
    suspend fun removeTag(id: String) = write { deleteTag(id) }
    suspend fun setTag(taskId: String, tagId: String, on: Boolean) = write {
        if (on) putTaskTags(listOf(TaskTag(taskId, tagId))) else deleteTaskTag(taskId, tagId)
    }

    // --- liste e cartelle

    suspend fun putList(list: TaskList) = write {
        val new = lists().none { it.id == list.id }
        putLists(listOf(if (new) list.copy(position = (lists().maxOfOrNull { it.position } ?: -1) + 1) else list))
    }

    suspend fun removeList(id: String) = write {
        deleteList(id)
        settings()?.takeIf { it.defaultListId == id }?.let { putSettings(it.copy(defaultListId = null)) }
    }

    suspend fun putFolder(folder: Folder) = write {
        val new = folders().none { it.id == folder.id }
        putFolders(listOf(if (new) folder.copy(position = (folders().maxOfOrNull { it.position } ?: -1) + 1) else folder))
    }

    /** Le liste dentro la cartella restano, fuori da ogni cartella. */
    suspend fun removeFolder(id: String) = write {
        putLists(lists().filter { it.folderId == id }.map { it.copy(folderId = null) })
        deleteFolder(id)
    }

    /** Ordine e cartella di tutte le liste, come appaiono nella pagina principale. */
    suspend fun orderLists(order: List<Pair<String, String?>>) = write {
        val byId = lists().associateBy { it.id }
        putLists(order.mapIndexedNotNull { i, (id, folder) -> byId[id]?.copy(position = i, folderId = folder) })
    }

    suspend fun setSort(view: String, sort: SortMode) = write {
        val list = lists().find { it.id == Views.listId(view) }
        if (list != null) putLists(listOf(list.copy(sort = sort)))
        else (settings() ?: Settings()).let { putSettings(it.copy(viewSort = it.viewSort + (view to sort))) }
    }

    suspend fun editSettings(edit: (Settings) -> Settings) = write { putSettings(edit(settings() ?: Settings())) }

    // --- promemoria

    /** Segna come mostrati i promemoria arrivati a [now] e li restituisce. */
    suspend fun takeDueReminders(now: LocalDateTime): List<Task> = mutex.withLock {
        db.withTransaction {
            val due = dao.tasks().filter { t -> t.nextReminder?.let { it <= now } == true }
            dao.putTasks(due.map { it.copy(reminderShown = true, snoozedUntil = null) })
            due
        }
    }

    suspend fun snooze(id: String, until: LocalDateTime) = write {
        task(id)?.let { putTasks(listOf(it.copy(snoozedUntil = until, reminderShown = false))) }
    }

    /** Sostituisce tutto con il contenuto di un backup già controllato. */
    suspend fun replaceAll(data: Dataset) = write {
        // il calendario già in uso resta quello, anche se il backup è di prima che fosse creato
        val calendar = settings()?.calendarId ?: data.settings.calendarId
        clearFolders(); clearLists(); clearTags()
        putFolders(data.folders); putLists(data.lists); putTasks(data.tasks)
        putSteps(data.steps); putTags(data.tags); putTaskTags(data.taskTags)
        putSettings(data.settings.copy(calendarId = calendar))
    }

    companion object {
        @Volatile private var instance: Store? = null

        /** Solo per i test: un database in memoria al posto di quello vero. */
        @VisibleForTesting fun use(store: Store?) { instance = store }

        fun get(context: Context): Store = instance ?: synchronized(this) {
            val app = context.applicationContext
            instance ?: Store(ShelfDatabase.open(app)) { Effects.request(app) }.also { instance = it }
        }
    }
}
