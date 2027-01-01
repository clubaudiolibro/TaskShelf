package it.clubaudiolibro.taskshelf

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.glance.layout.Column
import it.clubaudiolibro.taskshelf.core.Dataset
import it.clubaudiolibro.taskshelf.core.DayEntry
import it.clubaudiolibro.taskshelf.core.ThemeMode
import it.clubaudiolibro.taskshelf.core.Views
import it.clubaudiolibro.taskshelf.data.ShelfDatabase
import it.clubaudiolibro.taskshelf.data.Store
import it.clubaudiolibro.taskshelf.widget.Backdrop
import it.clubaudiolibro.taskshelf.widget.ChoiceRow
import it.clubaudiolibro.taskshelf.widget.WidgetConfigActivity
import it.clubaudiolibro.taskshelf.widget.WidgetContent
import it.clubaudiolibro.taskshelf.widget.WidgetFrame
import it.clubaudiolibro.taskshelf.widget.WidgetPrefs
import it.clubaudiolibro.taskshelf.widget.WidgetRow
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** L'app vera su uno schermo simulato; le immagini restano in app/build/schermate. */
@OptIn(ExperimentalTestApi::class, ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = "it-rIT-w412dp-h900dp-xhdpi")
class ScreensTest {
    private val today = LocalDate.now()
    private lateinit var db: ShelfDatabase
    private lateinit var store: Store

    @get:Rule(order = 0)
    val data = object : ExternalResource() {
        override fun before() = runBlocking {
            db = memoryDatabase()
            store = Store(db)
            Store.use(store)
            store.replaceAll(sample(today))
        }
        override fun after() = Store.use(null)
    }

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private fun load(): Dataset = runBlocking { store.load() }

    private fun save(view: View, name: String) {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/schermate").apply { mkdirs() }.resolve("$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.runOnUiThread { save(rule.activity.window.decorView, name) }
    }

    /** Foglio o finestra in primo piano. */
    private fun window(name: String) {
        rule.waitForIdle()
        rule.runOnUiThread { save(ShadowDialog.getLatestDialog().window!!.decorView, name) }
    }

    private fun tap(text: String) {
        val node = hasText(text) or hasContentDescription(text)
        rule.waitUntilAtLeastOneExists(node, 10_000)
        rule.onAllNodes(node).onFirst().performClick()
        rule.waitForIdle()
    }

    private fun see(text: String) = rule.waitUntilAtLeastOneExists(hasText(text), 10_000)

    @Test
    fun `giro delle schermate`() {
        see("Mattina")
        shot("1-oggi")
        tap("Liste")
        see("Viste")
        shot("2-liste")
        tap("Cose da fare")
        see("Prossimi giorni")
        shot("3-lista")
        tap("Rinnovare la carta d'identità")
        see("Quando ricordarmelo")
        shot("4-dettaglio")
        tap("Indietro")
        tap("Calendario")
        see("dom")
        shot("5-calendario")
        tap("Cerca")
        rule.onNode(hasSetTextAction()).performTextInput("caff")
        see("Caffè in grani")
        shot("6-cerca")
        tap("Liste")
        tap("Impostazioni")
        see("Copia settimanale")
        shot("7-impostazioni")
        runBlocking { store.editSettings { it.copy(theme = ThemeMode.DARK) } }
        tap("Indietro")
        tap("Oggi")
        see("Mattina")
        shot("8-oggi-scuro")
        tap("Calendario")
        shot("9-calendario-scuro")
    }

    @Test
    fun `aggiungere, spuntare e annullare`() {
        see("Mattina")
        tap("Nuova attività")
        rule.waitUntilAtLeastOneExists(hasSetTextAction(), 10_000)
        rule.onNode(hasSetTextAction()).performTextInput("Comprare il pane")
        window("10-aggiunta")
        rule.onAllNodes(hasText("Scadenza")).onFirst().performClick()
        rule.waitForIdle()
        tap("Domani")
        window("11-scadenza")
        tap("Nessuna"); tap("Salva")
        rule.onNode(hasSetTextAction()).performImeAction()
        rule.waitUntil(10_000) { load().tasks.any { it.title == "Comprare il pane" && it.myDay == today && it.dueDate == null } }
        tap("Completa Ritirare il pacco")
        rule.waitUntil(10_000) { load().task("a2")!!.done }
        tap("Annulla")
        rule.waitUntil(10_000) { !load().task("a2")!!.done }
    }

    @Test
    fun `modificare una attivita`() {
        see("Mattina")
        tap("Liste"); tap("Cose da fare"); tap("Prenotare il dentista")
        see("Quando ricordarmelo")
        tap("Sera")
        rule.waitUntil(10_000) { load().task("a9")!!.reminderAt?.hour == 18 }
        tap("Ripeti"); tap("Ogni mese")
        rule.waitUntil(10_000) { load().task("a9")!!.let { it.recurrence != null && it.dueDate == today } }
        rule.onNode(hasContentDescription("Nuova sottoattività")).performScrollTo().performTextInput("Cercare il numero")
        rule.onNode(hasContentDescription("Nuova sottoattività")).performImeAction()
        rule.waitUntil(10_000) { load().stepsOf("a9").singleOrNull()?.title == "Cercare il numero" }
        rule.onNode(hasContentDescription("Titolo")).performTextInput("!")
        rule.waitUntil(10_000) { load().task("a9")!!.title.contains("!") }
        tap("Elimina attività")
        rule.waitUntil(10_000) { load().task("a9") == null }
        see("Cose da fare")
    }

    @Test
    fun sottolivelli() {
        see("Mattina")
        // la finestra della lista ha un campo di testo, che qui non sta mai fermo: si prova in scripts/smoke_test.py
        runBlocking { store.putList(load().list("fare")!!.copy(stepLevels = 2)) }
        tap("Liste"); tap("Cose da fare")
        tap("Rinnovare la carta d'identità")
        see("Quando ricordarmelo")
        val node = "Prenotare l'appuntamento in Comune"
        rule.onNode(hasContentDescription("Espandi $node")).performScrollTo().performClick()
        val field = hasContentDescription("Nuova sottoattività in $node")
        rule.waitUntilAtLeastOneExists(field, 10_000)
        listOf("Cercare il numero", "Scegliere il giorno").forEachIndexed { i, text ->
            rule.onNode(field).performScrollTo().performTextInput(text)
            rule.onNode(field).performImeAction()
            rule.waitUntil(10_000) { load().steps.count { it.parentId == "s2" } == i + 1 }
        }
        rule.onNode(hasContentDescription("Completa: Cercare il numero")).performScrollTo().performClick()
        rule.waitUntil(10_000) { load().steps.any { it.parentId == "s2" && it.done } }
        rule.onNode(hasContentDescription("Nuova sottoattività")).performScrollTo()
        shot("13-sottolivelli")
        tap("Indietro")
        tap("Espandi Rinnovare la carta d'identità")
        see("Scegliere il giorno")
        shot("14-lista-nodi")
        tap("Comprimi $node")
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("Scegliere il giorno")).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun `impostazioni della lista`() {
        see("Mattina"); tap("Liste"); tap("Cose da fare"); tap("Opzioni")
        // il campo di testo nella finestra qui non sta mai fermo: il tempo si fa passare a mano
        rule.mainClock.autoAdvance = false
        rule.onAllNodes(hasText("Modifica lista")).onFirst().performClick()
        repeat(5) { rule.mainClock.advanceTimeBy(150); shadowOf(Looper.getMainLooper()).runToNextTask() }
        rule.runOnUiThread { save(ShadowDialog.getLatestDialog().window!!.decorView, "12-lista-impostazioni") }
    }

    @Test
    fun widget() {
        val context = rule.activity
        val now = load()
        // l'elenco vero scorre e qui resta vuoto: le sue righe si guardano a parte
        val list = Views.list("fare")
        val bought = Views.list("comprare")
        val contents = listOf<Triple<String, String, @Composable () -> Unit>>(
            Triple("w1-vuoto", "Oggi") { WidgetContent(context, now, 1, Views.MY_DAY, Backdrop.LIGHT, false, today) },
            Triple("w2-oggi", "idraulico") {
                WidgetFrame(context, now, 1, Views.MY_DAY, Backdrop.LIGHT, false) { Column { Views.day(now, today, today).forEach { WidgetRow(context, now, it, true, today) } } }
            },
            Triple("w3-lista", "idraulico") {
                WidgetFrame(context, now, 1, list, Backdrop.LIGHT, false) { Column { Views.open(now, list, today).forEach { WidgetRow(context, now, DayEntry(it, null), false, today) } } }
            },
            Triple("w4-scelta", "Luoghi") {
                WidgetFrame(context, now, 1, bought, Backdrop.LIGHT, true) {
                    Column { listOf(Views.MY_DAY, Views.STARRED, list, bought, Views.list("luoghi")).forEach { ChoiceRow(context, now, it, it == bought, today) } }
                }
            },
        )
        contents.forEach { (name, expected, content) ->
            val remote = runBlocking { GlanceRemoteViews().compose(context, DpSize(340.dp, 380.dp)) { content() }.remoteViews }
            rule.runOnUiThread {
                val parent = FrameLayout(context).apply { setBackgroundColor(0xFF8D8FC4.toInt()); setPadding(20, 20, 20, 20) }
                context.addContentView(parent, FrameLayout.LayoutParams(720, 800))
                parent.addView(remote.apply(context, parent))
            }
            rule.waitForIdle()
            rule.runOnUiThread {
                val parent = (context.window.decorView.findViewById<FrameLayout>(android.R.id.content)).let { it.getChildAt(it.childCount - 1) }
                parent.measure(View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY))
                parent.layout(0, 0, 720, 800)
                save(parent, name)
                val texts = ArrayList<View>()
                parent.findViewsWithText(texts, expected, View.FIND_VIEWS_WITH_TEXT)
                assertTrue(texts.isNotEmpty())
            }
        }
    }

    @Test
    fun widgetSettings() {
        val screen = Robolectric.buildActivity(WidgetConfigActivity::class.java, WidgetConfigActivity.intent(rule.activity, 7)).setup()
        rule.waitUntilAtLeastOneExists(hasText("Trasparente"), 5_000)
        rule.onNode(hasText("Trasparente")).performClick()
        rule.waitForIdle()
        rule.runOnUiThread { save(screen.get().window.decorView, "w5-impostazioni") }
        val prefs = WidgetPrefs(rule.activity)
        assertEquals(Backdrop.CLEAR, prefs.backdrop(7))
        rule.onAllNodes(hasText("Luoghi da visitare")).onLast().performScrollTo().performClick()
        rule.waitUntil(5_000) { prefs.view(7) == Views.list("luoghi") }
        prefs.forget(7)
        assertEquals(Views.MY_DAY to Backdrop.LIGHT, prefs.view(7) to prefs.backdrop(7))
    }
}
