package it.clubaudiolibro.taskshelf.widget

import android.content.Context
import androidx.core.content.edit
import it.clubaudiolibro.taskshelf.core.Views

/** La vista scelta per ogni widget sulla Home. */
class WidgetPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("widget", Context.MODE_PRIVATE)
    fun view(id: Int): String = prefs.getString("vista_$id", null) ?: Views.MY_DAY
    fun setView(id: Int, view: String) = prefs.edit(commit = true) { putString("vista_$id", view) }
    fun forget(id: Int) = prefs.edit { remove("vista_$id") }
}
