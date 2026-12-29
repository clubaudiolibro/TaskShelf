/*
 * Derivato da DriveBackup.kt di FilmShelf e MyBorsello (clubaudiolibro, GPL-3.0-or-later).
 * Copyright (C) 2026 clubaudiolibro
 */

package it.clubaudiolibro.taskshelf.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import it.clubaudiolibro.taskshelf.core.Backup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit

// drive.file only reaches the files the app created itself
private const val SCOPE = "https://www.googleapis.com/auth/drive.file"
private const val FOLDER_NAME = "TaskShelf backup"
private const val FOLDER_MIME = "application/vnd.google-apps.folder"
private const val KEPT_BACKUPS = 4
private const val DAY_MILLIS = 24L * 60 * 60 * 1000
private const val WEEK_MILLIS = 7 * DAY_MILLIS

/** Una copia presente su Drive. */
data class DriveCopy(val id: String, val name: String)

/**
 * Una volta a settimana, con il Wi-Fi, una copia di tutti i dati va nella
 * cartella "TaskShelf backup" di Google Drive; restano le ultime quattro.
 * Stesso metodo di MyBorsello. Il file non è cifrato.
 */
class DriveBackup(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("drive", Context.MODE_PRIVATE)
    val access = GoogleAccess(app, SCOPE)
    private val json = Json { ignoreUnknownKeys = true }

    val enabled: Boolean get() = prefs.getBoolean("enabled", false)
    val lastBackupMillis: Long get() = prefs.getLong("last", 0L)

    /**
     * What to tell the user when the weekly copy is not getting through, or null.
     * A missed day or two is normal, as the job tries again every day.
     */
    fun overdueNotice(): String? {
        if (!enabled) return null
        val problem = prefs.getString("problem", null)
        val last = lastBackupMillis
        val days = (System.currentTimeMillis() - last) / DAY_MILLIS
        return when {
            last == 0L -> problem?.let { "Il backup su Drive non è ancora riuscito. $it." }
            days < 9 -> null
            else -> "L'ultimo backup su Drive è di $days giorni fa." + (problem?.let { " $it." } ?: "")
        }
    }

    /** Turns the weekly backup on and makes the first copy straight away; null when it worked. */
    suspend fun connect(token: String): String? {
        prefs.edit().putBoolean("enabled", true).apply()
        schedule(app)
        return backUp(token)
    }

    fun disconnect() {
        prefs.edit().putBoolean("enabled", false).remove("folder").remove("problem").apply()
        WorkManager.getInstance(app).cancelUniqueWork("driveBackup")
    }

    /** null when the copy is on Drive, otherwise what went wrong. */
    suspend fun backUpNow(): String? =
        when (val a = access.authorize()) {
            is Authorization.Granted -> backUp(a.token)
            is Authorization.Failed -> a.reason
            is Authorization.NeedsConsent -> GoogleAccess.CONSENT_AGAIN
        }

    /** What the weekly job runs: nothing unless a week has passed and Wi-Fi is on. */
    suspend fun backUpIfDue() {
        if (!enabled || System.currentTimeMillis() - lastBackupMillis < WEEK_MILLIS || !onWifi()) return
        when (val a = access.authorize()) {
            is Authorization.Granted -> backUp(a.token)
            // the consent screen needs the user: the home screen says so
            is Authorization.NeedsConsent -> remember(GoogleAccess.CONSENT_AGAIN)
            is Authorization.Failed -> remember(a.reason)
        }
    }

    private fun remember(problem: String) {
        prefs.edit().putString("problem", problem.trimEnd('.')).apply()
    }

    private suspend fun backUp(token: String): String? = mutex.withLock {
        val problem = try {
            val data = Store.get(app).load()
            upload(token, Backup.encode(data, System.currentTimeMillis()).toByteArray())
        } catch (_: UnauthorizedException) {
            access.clearToken(token)
            "Google ha rifiutato l'accesso: riprova"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "Connessione a Drive non riuscita (${e.javaClass.simpleName})"
        }
        if (problem == null) prefs.edit().putLong("last", System.currentTimeMillis()).remove("problem").apply()
        else remember(problem)
        problem
    }

    /** Le copie presenti su Drive, dalla più recente. */
    suspend fun copies(token: String): List<DriveCopy> {
        val folder = findFolder(token) ?: return emptyList()
        return list(token, folder).map { DriveCopy(it.id, it.name) }
    }

    suspend fun download(token: String, id: String): String =
        call(token, Request.Builder().url("$FILES_URL/$id?alt=media").build()) {
            if (!it.isSuccessful) throw IOException(driveError(it))
            it.body.string()
        }

    private suspend fun list(token: String, folder: String): List<DriveFile> {
        val url = FILES_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", "'$folder' in parents and trashed = false")
            .addQueryParameter("orderBy", "createdTime desc")
            .addQueryParameter("fields", "files(id,name)")
            .addQueryParameter("pageSize", "100")
            .build()
        return call(token, Request.Builder().url(url).build()) {
            if (!it.isSuccessful) throw IOException(driveError(it))
            json.decodeFromString(DriveFileList.serializer(), it.body.string()).files
        }
    }

    /** La cartella creata dall'app, anche dopo una reinstallazione. */
    private suspend fun findFolder(token: String): String? {
        val known = prefs.getString("folder", null)
        if (known != null && exists(token, known)) return known
        val url = FILES_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", "name = '$FOLDER_NAME' and mimeType = '$FOLDER_MIME' and trashed = false")
            .addQueryParameter("orderBy", "createdTime desc")
            .addQueryParameter("fields", "files(id)")
            .build()
        val found = call(token, Request.Builder().url(url).build()) {
            if (!it.isSuccessful) throw IOException(driveError(it))
            json.decodeFromString(DriveFileList.serializer(), it.body.string()).files.firstOrNull()?.id
        }
        if (found != null) prefs.edit().putString("folder", found).apply()
        return found
    }

    private suspend fun upload(token: String, bytes: ByteArray): String? {
        val folder = folderId(token) ?: return lastProblem ?: "Cartella su Drive non creata"
        val metadata = json.encodeToString(
            DriveFileMetadata.serializer(),
            DriveFileMetadata(
                name = "taskshelf-backup-${LocalDate.now()}.json",
                mimeType = "application/json",
                parents = listOf(folder),
            ),
        )
        val body = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(metadata.toRequestBody(jsonType))
            .addPart(bytes.toRequestBody(jsonType))
            .build()
        val problem = call(
            token,
            Request.Builder().url("$UPLOAD_URL?uploadType=multipart").post(body).build(),
        ) { if (it.isSuccessful) null else driveError(it) }
        if (problem == null) deleteOldBackups(token, folder)
        return problem
    }

    private var lastProblem: String? = null

    private fun driveError(response: Response) = GoogleAccess.error("Drive", response)

    private suspend fun folderId(token: String): String? {
        findFolder(token)?.let { return it }
        val created = call(
            token,
            Request.Builder()
                .url(FILES_URL)
                .post(
                    json.encodeToString(
                        DriveFileMetadata.serializer(),
                        DriveFileMetadata(name = FOLDER_NAME, mimeType = FOLDER_MIME),
                    ).toRequestBody(jsonType)
                )
                .build(),
        ) {
            if (it.isSuccessful) json.decodeFromString(DriveFile.serializer(), it.body.string()).id
            else { lastProblem = driveError(it); null }
        } ?: return null
        prefs.edit().putString("folder", created).apply()
        return created
    }

    // the user may have deleted the folder in Drive
    private suspend fun exists(token: String, id: String): Boolean =
        call(token, Request.Builder().url("$FILES_URL/$id?fields=id,trashed").build()) {
            it.isSuccessful && !json.decodeFromString(DriveFile.serializer(), it.body.string()).trashed
        }

    private suspend fun deleteOldBackups(token: String, folder: String) {
        list(token, folder).drop(KEPT_BACKUPS).forEach { file ->
            call(token, Request.Builder().url("$FILES_URL/${file.id}").delete().build()) {}
        }
    }

    private suspend fun <T> call(token: String, request: Request, block: (Response) -> T): T = access.call(token, request, block)

    private fun onWifi(): Boolean {
        val connectivity = app.getSystemService(ConnectivityManager::class.java) ?: return false
        val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    companion object {
        private const val FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        private val jsonType = "application/json; charset=UTF-8".toMediaType()
        private val mutex = Mutex()

        /** Checks once a day, on an unmetered network, whether the weekly copy is due. */
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "driveBackup",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<DriveBackupWorker>(1, TimeUnit.DAYS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                    .build(),
            )
        }
    }
}

class DriveBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        DriveBackup(applicationContext).backUpIfDue()
        return Result.success()
    }
}

@Serializable
private data class DriveFileMetadata(
    val name: String,
    val mimeType: String,
    val parents: List<String>? = null,
)

@Serializable private data class DriveFile(val id: String = "", val name: String = "", val trashed: Boolean = false)
@Serializable private data class DriveFileList(val files: List<DriveFile> = emptyList())
