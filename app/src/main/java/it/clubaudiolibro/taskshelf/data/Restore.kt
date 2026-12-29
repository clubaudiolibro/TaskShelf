package it.clubaudiolibro.taskshelf.data

import android.content.Context
import it.clubaudiolibro.taskshelf.core.Backup
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Ripristino: controlla il file, salva i dati attuali, poi sostituisce. */
object Restore {
    fun safetyCopy(context: Context): File = File(context.filesDir, "prima-del-ripristino.json")

    suspend fun run(context: Context, store: Store, text: String) = withContext(Dispatchers.IO) {
        val incoming = Backup.decode(text)
        val current = Backup.encode(store.load(), System.currentTimeMillis())
        val temp = File(context.filesDir, "prima-del-ripristino.tmp")
        temp.writeText(current)
        if (!temp.renameTo(safetyCopy(context))) temp.copyTo(safetyCopy(context), overwrite = true)
        store.replaceAll(incoming)
    }
}
