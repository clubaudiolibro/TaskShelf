package it.clubaudiolibro.taskshelf

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.clubaudiolibro.taskshelf.core.ThemeMode
import it.clubaudiolibro.taskshelf.ui.AppRoot
import it.clubaudiolibro.taskshelf.ui.Routes
import it.clubaudiolibro.taskshelf.ui.theme.ShelfTheme
import it.clubaudiolibro.taskshelf.ui.theme.isNight
import java.util.Locale

/** L'interfaccia è solo in italiano, calendari compresi. */
fun italian(base: Context): Context {
    val config = Configuration(base.resources.configuration)
    config.setLocale(Locale.ITALY)
    Locale.setDefault(Locale.ITALY)
    return base.createConfigurationContext(config)
}

class MainActivity : ComponentActivity() {
    private val model: AppViewModel by viewModels()

    override fun attachBaseContext(base: Context) = super.attachBaseContext(italian(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // non dopo una rotazione, né riaprendo l'app dalle recenti
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) follow(intent)
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            val mode = state.data?.settings?.theme ?: ThemeMode.AUTO
            val night = isNight(mode)
            LaunchedEffect(night) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (night) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                enableEdgeToEdge(bars, bars)
            }
            ShelfTheme(mode) { AppRoot(model, state) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    override fun onStart() {
        super.onStart()
        model.onForeground()
    }

    /** L'attività è aperta anche alle altre app: si accettano solo queste due pagine. */
    private fun follow(intent: Intent) {
        val value = intent.data?.lastPathSegment ?: return
        when (intent.action) {
            OPEN_TASK -> model.request(Routes.task(value))
            OPEN_VIEW -> model.request(Routes.view(value))
        }
    }

    companion object {
        private const val OPEN_TASK = "it.clubaudiolibro.taskshelf.ATTIVITA"
        private const val OPEN_VIEW = "it.clubaudiolibro.taskshelf.VISTA"

        fun openTask(context: Context, id: String) = open(context, OPEN_TASK, id)
        fun openView(context: Context, view: String) = open(context, OPEN_VIEW, view)

        private fun open(context: Context, action: String, value: String) =
            Intent(context, MainActivity::class.java).setAction(action)
                .setData(Uri.Builder().scheme("taskshelf").authority("apri").appendPath(value).build())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
