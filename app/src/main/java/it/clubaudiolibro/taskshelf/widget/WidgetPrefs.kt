package it.clubaudiolibro.taskshelf.widget

import android.content.Context
import androidx.core.content.edit
import it.clubaudiolibro.taskshelf.core.Views
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Quanto si vede la foto della Home dietro alle schede. */
enum class Backdrop(val title: String, val alpha: Float) { SOLID("Pieno", 1f), LIGHT("Leggero", 0.6f), CLEAR("Trasparente", 0.25f) }

/** Cosa mostra ogni widget sulla Home e con che sfondo. */
class WidgetPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("widget", Context.MODE_PRIVATE)

    fun view(id: Int): String = prefs.getString("vista_$id", null) ?: Views.MY_DAY
    fun setView(id: Int, view: String) = save { putString("vista_$id", view) }

    fun backdrop(id: Int): Backdrop = Backdrop.entries.find { it.name == prefs.getString("sfondo_$id", null) } ?: Backdrop.LIGHT
    fun setBackdrop(id: Int, backdrop: Backdrop) = save { putString("sfondo_$id", backdrop.name) }

    fun forget(id: Int) = save { remove("vista_$id"); remove("sfondo_$id") }

    private fun save(change: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs.edit(commit = true, action = change)
        edits.update { it + 1 }
    }

    companion object {
        private val edits = MutableStateFlow(0)
        private val open = MutableStateFlow(emptySet<Int>())

        /** Cambia a ogni scelta: un widget già in memoria se ne accorge solo così. */
        val changes: StateFlow<Int> = edits

        /** I widget che in questo momento mostrano l'elenco delle liste. */
        val choosing: StateFlow<Set<Int>> = open
        fun setChoosing(id: Int, on: Boolean) = open.update { if (on) it + id else it - id }
    }
}
