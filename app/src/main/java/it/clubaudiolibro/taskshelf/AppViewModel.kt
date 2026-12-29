package it.clubaudiolibro.taskshelf

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.clubaudiolibro.taskshelf.core.Dataset
import it.clubaudiolibro.taskshelf.core.Task
import it.clubaudiolibro.taskshelf.data.Store
import java.time.LocalDate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    /** null finché il database non è stato letto. */
    val data: Dataset? = null,
    val today: LocalDate = LocalDate.now(),
)

/** Un messaggio in basso, con l'eventuale "Annulla". */
data class Message(val text: String, val undo: (suspend () -> Unit)? = null)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    val store = Store.get(application)

    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()

    private val messages = Channel<Message>(Channel.BUFFERED)
    val messageFlow = messages.receiveAsFlow()

    /** La pagina chiesta da una notifica o dal widget. */
    private val _requested = MutableStateFlow<String?>(null)
    val requested = _requested.asStateFlow()

    init {
        viewModelScope.launch {
            store.prepare()
            store.observe().collect { data -> _state.update { it.copy(data = data) } }
        }
    }

    fun request(route: String?) {
        _requested.value = route
    }

    /** Il giorno può essere cambiato mentre l'app era in secondo piano. */
    fun onForeground() = _state.update { it.copy(today = LocalDate.now()) }

    fun message(text: String, undo: (suspend () -> Unit)? = null) {
        messages.trySend(Message(text, undo))
    }

    /** Ogni modifica al database parte da qui. */
    fun change(block: suspend Store.() -> Unit) {
        viewModelScope.launch { store.block() }
    }

    fun edit(task: Task, edit: (Task) -> Task) = change { editTask(task.id, edit) }

    fun toggleDone(task: Task) {
        change { setDone(task.id, !task.done) }
        if (!task.done) message("Completata") { store.setDone(task.id, false) }
    }

    fun toggleMyDay(task: Task) {
        val today = state.value.today
        edit(task) { it.copy(myDay = if (it.myDay == today) null else today) }
    }

    fun delete(tasks: List<Task>) {
        if (tasks.isEmpty()) return
        viewModelScope.launch {
            val removed = store.removeTasks(tasks.map { it.id })
            message(if (tasks.size == 1) "Attività eliminata" else "${tasks.size} attività eliminate") { store.putBack(removed) }
        }
    }
}
