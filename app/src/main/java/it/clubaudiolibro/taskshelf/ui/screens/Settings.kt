package it.clubaudiolibro.taskshelf.ui.screens

import android.content.Intent
import android.provider.Settings as SystemSettings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import it.clubaudiolibro.taskshelf.AppViewModel
import it.clubaudiolibro.taskshelf.BuildConfig
import it.clubaudiolibro.taskshelf.core.Dataset
import it.clubaudiolibro.taskshelf.core.Tag
import it.clubaudiolibro.taskshelf.core.ThemeMode
import it.clubaudiolibro.taskshelf.reminders.Reminders
import it.clubaudiolibro.taskshelf.ui.components.ChoiceDialog
import it.clubaudiolibro.taskshelf.ui.components.FieldRow
import it.clubaudiolibro.taskshelf.ui.components.ScreenTitle
import it.clubaudiolibro.taskshelf.ui.components.SectionTitle
import it.clubaudiolibro.taskshelf.ui.components.ShelfDialog
import it.clubaudiolibro.taskshelf.ui.components.TintPicker
import it.clubaudiolibro.taskshelf.ui.theme.Shelf

private val themes = listOf(ThemeMode.AUTO to "Come il telefono", ThemeMode.LIGHT to "Chiaro", ThemeMode.DARK to "Scuro")

@Composable
fun SettingsScreen(model: AppViewModel, data: Dataset, back: () -> Unit) {
    val context = LocalContext.current
    val google = rememberGoogleActions(model)
    var dialog by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf<Tag?>(null) }
    var notifications by remember { mutableStateOf(Reminders.allowed(context)) }
    LifecycleResumeEffect(Unit) {
        notifications = Reminders.allowed(context)
        onPauseOrDispose { }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Impostazioni", back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            Group("Generali") {
                FieldRow(Icons.Rounded.DarkMode, "Tema", value = themes.first { it.first == data.settings.theme }.second, onClick = { dialog = "theme" })
                FieldRow(
                    Icons.AutoMirrored.Rounded.List, "Lista per le attività nuove", value = data.defaultList?.name ?: "Nessuna",
                    enabled = data.lists.isNotEmpty(), onClick = { dialog = "list" },
                )
                FieldRow(
                    Icons.Rounded.Notifications, "Notifiche", value = if (notifications) "Attive" else "Bloccate",
                    onClick = { context.startActivity(Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(SystemSettings.EXTRA_APP_PACKAGE, context.packageName)) },
                )
            }
            if (data.tags.isNotEmpty()) Group("Etichette") {
                data.tags.forEach { t ->
                    val count = data.taskTags.count { it.tagId == t.id }
                    FieldRow(Icons.AutoMirrored.Rounded.Label, "#${t.name}", value = if (count == 1) "1 attività" else "$count attività", onClick = { tag = t })
                }
            }
            Group("Google Calendar") {
                FieldRow(
                    Icons.Rounded.Event, "Calendario TaskShelf",
                    detail = "Un calendario a parte con tutte le attività che hanno una data. Quello che cambi in Google Calendar non torna qui.",
                    trailing = { Switch(google.calendarOn, google::switchCalendar, enabled = !google.busy) },
                )
                google.calendarProblem?.let { Warning(it) }
                if (google.calendarOn) FieldRow(Icons.Rounded.Sync, "Aggiorna ora", enabled = !google.busy, onClick = { google.syncCalendar() })
            }
            Group("Backup su Google Drive") {
                FieldRow(
                    Icons.Rounded.CloudUpload, "Copia settimanale",
                    detail = "Con il Wi-Fi, nella cartella «TaskShelf backup». Restano le ultime 4 copie. Il file non è cifrato. " +
                        (google.lastBackup?.let { "Ultimo backup: $it." } ?: "Nessun backup ancora."),
                    trailing = { Switch(google.driveOn, google::switchDrive, enabled = !google.busy) },
                )
                google.overdueNotice?.let { Warning(it) }
                if (google.driveOn) FieldRow(Icons.Rounded.Sync, "Fai ora", enabled = !google.busy, onClick = { google.backUpNow() })
            }
            Group("Ripristino ed esportazione") {
                FieldRow(Icons.Rounded.CloudDownload, "Ripristina da Google Drive", enabled = !google.busy, onClick = { google.restoreFromDrive() })
                FieldRow(Icons.Rounded.FileOpen, "Ripristina da un file del telefono", enabled = !google.busy, onClick = google::restoreFromFile)
                if (google.hasSafetyCopy) {
                    FieldRow(Icons.Rounded.History, "Torna ai dati di prima dell'ultimo ripristino", enabled = !google.busy, onClick = { google.restoreSafetyCopy() })
                }
                FieldRow(Icons.Rounded.Save, "Esporta tutto in un file", enabled = !google.busy, onClick = google::export)
            }
            Text(
                "TaskShelf ${BuildConfig.VERSION_NAME}", Modifier.padding(start = Shelf.margin, top = 16.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    GoogleDialogs(google)
    val close = { dialog = "" }
    when (dialog) {
        "theme" -> ChoiceDialog("Tema", themes, data.settings.theme, close) { mode -> close(); model.change { editSettings { it.copy(theme = mode) } } }
        "list" -> ChoiceDialog("Lista per le attività nuove", data.lists.map { it.id to it.name }, data.defaultList?.id, close) { id ->
            close()
            model.change { editSettings { it.copy(defaultListId = id) } }
        }
    }
    tag?.let { old ->
        var edited by remember(old.id) { mutableStateOf(old) }
        ShelfDialog("Etichetta", { tag = null }, "Salva", edited.name.isNotBlank(), {
            tag = null
            model.change { putTag(edited.copy(name = edited.name.trim().trimStart('#'))) }
        }) {
            OutlinedTextField(edited.name, { edited = edited.copy(name = it) }, Modifier.fillMaxWidth(), label = { Text("Nome") }, singleLine = true)
            TintPicker(edited.color) { edited = edited.copy(color = it) }
            TextButton({ tag = null; model.change { removeTag(old.id) } }) { Text("Elimina etichetta", color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    SectionTitle(title, Modifier.padding(horizontal = Shelf.margin))
    content()
}

@Composable
private fun Warning(text: String) {
    Text(text, Modifier.padding(horizontal = Shelf.margin, vertical = 8.dp), style = Shelf.detail, color = Shelf.colors.late)
}
