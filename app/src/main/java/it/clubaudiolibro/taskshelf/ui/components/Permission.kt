package it.clubaudiolibro.taskshelf.ui.components

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import it.clubaudiolibro.taskshelf.reminders.Reminders

/** Chiede il permesso delle notifiche la prima volta che si imposta un promemoria. */
@Composable
fun rememberNotificationPermission(context: Context, onResult: (Boolean) -> Unit = {}): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
    return { if (!Reminders.allowed(context)) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
}
