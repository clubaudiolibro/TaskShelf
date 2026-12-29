package it.clubaudiolibro.taskshelf.data

import android.content.Context
import it.clubaudiolibro.taskshelf.reminders.Reminders
import it.clubaudiolibro.taskshelf.widget.TaskWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Quello che segue ogni modifica: sveglia dei promemoria, widget e calendario di Google. */
object Effects {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var waiting: Job? = null

    /** Poco dopo l'ultima modifica, così scrivere un titolo non aggiorna tutto a ogni lettera. */
    @Synchronized
    fun request(context: Context) {
        waiting?.cancel()
        waiting = scope.launch {
            delay(400)
            scope.launch { run(context) }
        }
    }

    /** Subito, e finisce prima di tornare: serve a notifiche e widget, con l'app chiusa. */
    suspend fun run(context: Context) {
        val app = context.applicationContext
        Reminders.refresh(app)
        TaskWidget.refresh(app)
        CalendarSync.request(app)
    }
}
