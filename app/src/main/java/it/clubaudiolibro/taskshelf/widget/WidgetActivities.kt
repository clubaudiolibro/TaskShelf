package it.clubaudiolibro.taskshelf.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import it.clubaudiolibro.taskshelf.core.Dataset
import it.clubaudiolibro.taskshelf.core.Views
import it.clubaudiolibro.taskshelf.data.Effects
import it.clubaudiolibro.taskshelf.data.Store
import it.clubaudiolibro.taskshelf.italian
import it.clubaudiolibro.taskshelf.ui.components.FieldRow
import it.clubaudiolibro.taskshelf.ui.components.ListIcons
import it.clubaudiolibro.taskshelf.ui.components.Pill
import it.clubaudiolibro.taskshelf.ui.components.QuickAdd
import it.clubaudiolibro.taskshelf.ui.components.ScreenTitle
import it.clubaudiolibro.taskshelf.ui.components.SectionTitle
import it.clubaudiolibro.taskshelf.ui.screens.viewIcon
import it.clubaudiolibro.taskshelf.ui.theme.Shelf
import it.clubaudiolibro.taskshelf.ui.theme.ShelfTheme
import java.time.LocalDate
import kotlinx.coroutines.launch

/** Solo la riga per aggiungere, sopra la Home. */
class QuickAddActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(italian(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val view = intent.data?.lastPathSegment ?: Views.MY_DAY
        val store = Store.get(this)
        setContent {
            val data by produceState<Dataset?>(null) { store.prepare(); value = store.load() }
            val shown = data ?: return@setContent
            ShelfTheme(shown.settings.theme) {
                val today = LocalDate.now()
                Box(
                    Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { finish() }.navigationBarsPadding().imePadding(),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Surface(Modifier.padding(12.dp).clickable(remember { MutableInteractionSource() }, null) { }, shape = MaterialTheme.shapes.large) {
                        // resta aperta per aggiungerne altre; un tocco fuori la chiude
                        QuickAdd(shown, today, Views.listId(view), null, Modifier.padding(vertical = 14.dp)) { list, draft ->
                            lifecycleScope.launch { store.addTask(view, draft.title, today, list) { draft.applyTo(it, today) } }
                        }
                    }
                }
            }
        }
    }

    companion object {
        fun intent(context: Context, view: String): Intent = Intent(context, QuickAddActivity::class.java)
            .setData(Uri.Builder().scheme("taskshelf").authority("aggiungi").appendPath(view).build())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

/** Alla posa del widget, o dal suo ingranaggio: quale vista o lista mostrare e con che sfondo. */
class WidgetConfigActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(italian(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, result)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()
        val prefs = WidgetPrefs(this)
        val store = Store.get(this)
        fun pick(view: String) {
            prefs.setView(id, view)
            lifecycleScope.launch {
                Effects.run(this@WidgetConfigActivity)
                setResult(RESULT_OK, result)
                finish()
            }
        }
        setContent {
            val data by produceState<Dataset?>(null) { store.prepare(); value = store.load() }
            val shown = data ?: return@setContent
            ShelfTheme(shown.settings.theme) {
                Column(Modifier.fillMaxSize().background(Shelf.colors.page.back)) {
                    ScreenTitle("Widget")
                    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
                        val now = prefs.view(id)
                        var backdrop by remember { mutableStateOf(prefs.backdrop(id)) }
                        SectionTitle("Sfondo", Modifier.padding(horizontal = Shelf.margin))
                        Row(Modifier.padding(horizontal = Shelf.margin, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Backdrop.entries.forEach { choice ->
                                Pill(choice.title, choice == backdrop) {
                                    backdrop = choice
                                    prefs.setBackdrop(id, choice)
                                    lifecycleScope.launch { TaskWidget.refresh(this@WidgetConfigActivity) }
                                }
                            }
                        }
                        SectionTitle("Cosa mostrare", Modifier.padding(horizontal = Shelf.margin))
                        listOf(Views.MY_DAY, Views.STARRED, Views.PLANNED, Views.ALL).forEach { view ->
                            FieldRow(viewIcon(view), Views.title(shown, view), value = if (view == now) "Scelta" else null, onClick = { pick(view) })
                        }
                        shown.lists.forEach { list ->
                            val view = Views.list(list.id)
                            FieldRow(ListIcons.of(list.icon), list.name, value = if (view == now) "Scelta" else null, iconTint = Shelf.tint(list.color), onClick = { pick(view) })
                        }
                    }
                }
            }
        }
    }

    companion object {
        fun intent(context: Context, id: Int): Intent = Intent(context, WidgetConfigActivity::class.java)
            .setData(Uri.Builder().scheme("taskshelf").authority("widget").appendPath("$id").build())
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
