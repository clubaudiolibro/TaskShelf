package it.clubaudiolibro.taskshelf.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import it.clubaudiolibro.taskshelf.AppViewModel
import it.clubaudiolibro.taskshelf.core.Backup
import it.clubaudiolibro.taskshelf.core.BackupException
import it.clubaudiolibro.taskshelf.core.Format
import it.clubaudiolibro.taskshelf.data.Authorization
import it.clubaudiolibro.taskshelf.data.CalendarSync
import it.clubaudiolibro.taskshelf.data.DriveBackup
import it.clubaudiolibro.taskshelf.data.DriveCopy
import it.clubaudiolibro.taskshelf.data.GoogleAccess
import it.clubaudiolibro.taskshelf.data.Restore
import it.clubaudiolibro.taskshelf.ui.components.ShelfDialog
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Tutto quello che le impostazioni possono fare con calendario, backup e ripristino. */
class GoogleActions(private val context: Context, private val model: AppViewModel, private val scope: CoroutineScope) {
    private val store = model.store
    private val drive = DriveBackup(context)
    private val calendar = CalendarSync(context, store)

    var busy by mutableStateOf(false)
        private set
    var driveOn by mutableStateOf(drive.enabled)
        private set
    var calendarOn by mutableStateOf(calendar.enabled)
        private set
    var calendarProblem by mutableStateOf(calendar.problem)
        private set
    var overdueNotice by mutableStateOf(drive.overdueNotice())
        private set
    var hasSafetyCopy by mutableStateOf(Restore.safetyCopy(context).exists())
        private set
    private var lastMillis by mutableStateOf(drive.lastBackupMillis)

    /** Copie su Drive tra cui scegliere. */
    var copies by mutableStateOf<List<DriveCopy>?>(null)
    /** Il contenuto scelto, in attesa di conferma. */
    var pendingRestore by mutableStateOf<String?>(null)

    val lastBackup: String?
        get() = lastMillis.takeIf { it > 0 }?.let {
            Format.day(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate(), LocalDate.now()).lowercase()
        }

    internal var launchConsent: (IntentSenderRequest) -> Unit = {}
    internal var launchOpen: () -> Unit = {}
    internal var launchSave: (String) -> Unit = {}
    private var waiting: Pair<GoogleAccess, suspend (String) -> Unit>? = null

    private fun refresh() {
        driveOn = drive.enabled
        calendarOn = calendar.enabled
        calendarProblem = calendar.problem
        lastMillis = drive.lastBackupMillis
        overdueNotice = drive.overdueNotice()
        hasSafetyCopy = Restore.safetyCopy(context).exists()
    }

    private fun work(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupException) {
                model.message(e.message.orEmpty())
            } catch (e: Exception) {
                model.message("Non riuscito (${e.javaClass.simpleName})")
            } finally {
                busy = false
                refresh()
            }
        }
    }

    /** Chiede a Google il permesso, se serve con la sua schermata, poi esegue [then]. */
    private suspend fun with(access: GoogleAccess, then: suspend (String) -> Unit) {
        when (val a = access.authorize()) {
            is Authorization.Granted -> then(a.token)
            is Authorization.Failed -> model.message("Collegamento a Google non riuscito. ${a.reason}")
            is Authorization.NeedsConsent -> {
                waiting = access to then
                launchConsent(IntentSenderRequest.Builder(a.intent.intentSender).build())
            }
        }
    }

    internal fun consentResult(data: Intent?) {
        val (access, then) = waiting ?: return
        waiting = null
        work {
            when (val a = access.consentResult(data)) {
                is Authorization.Granted -> then(a.token)
                is Authorization.Failed -> model.message("Collegamento a Google non riuscito. ${a.reason}")
                is Authorization.NeedsConsent -> model.message("Collegamento a Google non riuscito")
            }
        }
    }

    fun switchCalendar(on: Boolean) {
        if (!on) {
            calendar.disconnect()
            refresh()
        } else work {
            with(calendar.access) { model.message(calendar.connect(it)?.let { p -> "Calendario non collegato. $p" } ?: "Calendario TaskShelf pronto su Google") }
        }
    }

    fun syncCalendar() = work { model.message(calendar.syncNow() ?: "Calendario aggiornato") }

    private fun report(problem: String?) = model.message(problem?.let { "Backup non riuscito. $it" } ?: "Backup fatto su Google Drive")

    fun switchDrive(on: Boolean) {
        if (!on) {
            drive.disconnect()
            refresh()
        } else work { with(drive.access) { report(drive.connect(it)) } }
    }

    fun backUpNow() = work { report(drive.backUpNow()) }

    fun restoreFromDrive() = work {
        with(drive.access) { token ->
            val found = drive.copies(token)
            if (found.isEmpty()) model.message("Su Drive non ci sono copie") else copies = found
        }
    }

    fun pickCopy(copy: DriveCopy) {
        copies = null
        work { with(drive.access) { token -> prepare(drive.download(token, copy.id)) } }
    }

    fun restoreFromFile() = launchOpen()

    fun restoreSafetyCopy() = work { prepare(withContext(Dispatchers.IO) { Restore.safetyCopy(context).readText() }) }

    /** Controlla il file prima di chiedere conferma. */
    private fun prepare(text: String) {
        Backup.decode(text)
        pendingRestore = text
    }

    internal fun opened(uri: Uri?) {
        if (uri == null) return
        work {
            prepare(withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } })
        }
    }

    fun confirmRestore() {
        val text = pendingRestore ?: return
        pendingRestore = null
        work {
            Restore.run(context, store, text)
            model.message("Dati ripristinati")
        }
    }

    fun export() = launchSave("taskshelf-${LocalDate.now()}.json")

    internal fun save(uri: Uri?) {
        if (uri == null) return
        work {
            val text = Backup.encode(store.load(), System.currentTimeMillis())
            withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.encodeToByteArray()) } }
            model.message("File salvato")
        }
    }
}

@Composable
fun rememberGoogleActions(model: AppViewModel): GoogleActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val actions = remember { GoogleActions(context, model, scope) }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { actions.consentResult(it.data) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { actions.opened(it) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { actions.save(it) }
    actions.launchConsent = consent::launch
    actions.launchOpen = { open.launch(arrayOf("*/*")) }
    actions.launchSave = save::launch
    return actions
}

@Composable
fun GoogleDialogs(actions: GoogleActions) {
    actions.copies?.let { list ->
        ShelfDialog("Quale copia?", { actions.copies = null }) {
            list.forEach { copy ->
                val name = copy.name.removePrefix("taskshelf-backup-").removeSuffix(".json")
                val label = runCatching { Format.day(LocalDate.parse(name), LocalDate.now()) }.getOrDefault(copy.name)
                TextButton({ actions.pickCopy(copy) }, Modifier.fillMaxWidth()) { Text(label) }
            }
        }
    }
    if (actions.pendingRestore != null) {
        ShelfDialog("Ripristinare?", { actions.pendingRestore = null }, "Ripristina", onConfirm = actions::confirmRestore) {
            Text("Tutti i dati di adesso vengono sostituiti con quelli del file. Prima ne salvo una copia di sicurezza.")
        }
    }
}
