package it.clubaudiolibro.taskshelf.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import it.clubaudiolibro.taskshelf.core.CalendarRules
import java.io.IOException
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** Il calendario non c'è più: l'ha eliminato l'utente da Google Calendar. */
class CalendarGoneException : Exception()

/** Le poche operazioni che servono su Google Calendar. */
interface CalendarRemote {
    suspend fun create(name: String, zone: String): String
    suspend fun exists(calendar: String): Boolean
    /** Crea l'evento o lo sostituisce. */
    suspend fun put(calendar: String, id: String, event: JsonObject)
    suspend fun delete(calendar: String, id: String)
    suspend fun ids(calendar: String): List<String>
}

/**
 * Le attività con una data vanno nel calendario "TaskShelf" del proprio account Google.
 * Solo dall'app a Google: quello che si cambia di là non torna indietro.
 * L'app vede e tocca soltanto il calendario che ha creato lei.
 */
class CalendarSync(context: Context, private val store: Store = Store.get(context), private val remoteFor: ((String) -> CalendarRemote)? = null) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("calendar", Context.MODE_PRIVATE)
    /** Per ogni evento già su Google, com'era l'ultima volta che è stato scritto. */
    private val sent: SharedPreferences = app.getSharedPreferences("calendar_events", Context.MODE_PRIVATE)
    val access = GoogleAccess(app, SCOPE)

    val enabled: Boolean get() = prefs.getBoolean("enabled", false)
    val problem: String? get() = prefs.getString("problem", null)

    private fun remote(token: String) = remoteFor?.invoke(token) ?: GoogleCalendar(access, token)

    /** Accende il collegamento, crea il calendario se manca e ci mette tutto; null se è riuscito. */
    suspend fun connect(token: String): String? = guarded(token) {
        mutex.withLock {
            val known = store.load().settings.calendarId
            val remote = remote(token)
            if (known == null || !remote.exists(known)) {
                val created = remote.create(NAME, ZoneId.systemDefault().id)
                sent.edit(commit = true) { clear() }
                store.editSettings { it.copy(calendarId = created) }
            }
            prefs.edit { putBoolean("enabled", true) }
        }
        sync(remote(token))
    }

    /** Il calendario resta su Google con quello che contiene. */
    fun disconnect() {
        prefs.edit { putBoolean("enabled", false).remove("problem") }
        WorkManager.getInstance(app).cancelUniqueWork(WORK)
    }

    /** null se è tutto a posto, altrimenti cosa non va. */
    suspend fun syncNow(): String? {
        if (!enabled) return null
        return when (val a = access.authorize()) {
            is Authorization.Granted -> guarded(a.token) { sync(remote(a.token)) }
            is Authorization.NeedsConsent -> GoogleAccess.CONSENT_AGAIN.also(::remember)
            is Authorization.Failed -> a.reason.also(::remember)
        }
    }

    suspend fun sync(remote: CalendarRemote) = mutex.withLock {
        val data = store.load()
        val calendar = data.settings.calendarId ?: throw CalendarGoneException()
        val wanted = CalendarRules.events(data, ZoneId.systemDefault())
        // dopo un ripristino o una reinstallazione si riparte da quello che c'è davvero su Google
        val known = if (sent.all.isEmpty()) remote.ids(calendar) else sent.all.keys.toList()
        known.filter { it !in wanted }.forEach { id ->
            remote.delete(calendar, id)
            sent.edit { remove(id) }
        }
        wanted.forEach { (id, event) ->
            val text = event.toString()
            if (sent.getString(id, null) != text) {
                remote.put(calendar, id, event)
                sent.edit { putString(id, text) }
            }
        }
    }

    private suspend fun guarded(token: String, block: suspend () -> Unit): String? {
        val problem = try {
            block()
            null
        } catch (_: UnauthorizedException) {
            access.clearToken(token)
            "Google ha rifiutato l'accesso: riprova"
        } catch (_: CalendarGoneException) {
            // eliminato apposta: non si ricrea finché non si riaccende l'interruttore
            sent.edit { clear() }
            store.editSettings { it.copy(calendarId = null) }
            disconnect()
            "Il calendario TaskShelf non c'è più su Google: riaccendi l'interruttore per ricrearlo"
        } catch (e: CancellationException) {
            throw e
        } catch (e: GoogleRefusal) {
            e.message
        } catch (e: IOException) {
            "Connessione a Google Calendar non riuscita (${e.javaClass.simpleName})"
        }
        remember(problem)
        return problem
    }

    private fun remember(problem: String?) = prefs.edit { putString("problem", problem) }

    companion object {
        private const val SCOPE = "https://www.googleapis.com/auth/calendar.app.created"
        private const val NAME = "TaskShelf"
        private const val WORK = "calendarSync"
        private val mutex = Mutex()

        /** Poco dopo una modifica, appena c'è rete; se non riesce ritenta da solo. */
        fun request(context: Context) {
            if (!context.getSharedPreferences("calendar", Context.MODE_PRIVATE).getBoolean("enabled", false)) return
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<CalendarWorker>()
                    .setInitialDelay(5, TimeUnit.SECONDS)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build(),
            )
        }
    }
}

class CalendarWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val sync = CalendarSync(applicationContext)
        val problem = sync.syncNow()
        return if (problem == null || !sync.enabled || runAttemptCount >= 6) Result.success() else Result.retry()
    }
}

/** Google ha risposto con un rifiuto. */
class GoogleRefusal(message: String) : IOException(message)

private class GoogleCalendar(private val access: GoogleAccess, private val token: String) : CalendarRemote {
    private val json = Json { ignoreUnknownKeys = true }
    private val type = "application/json; charset=UTF-8".toMediaType()

    private fun url(vararg parts: String) =
        "https://www.googleapis.com/calendar/v3/calendars".toHttpUrl().newBuilder().apply { parts.forEach { addPathSegment(it) } }

    private fun JsonObject.body() = toString().toRequestBody(type)
    private fun refuse(response: Response): Nothing = throw GoogleRefusal(GoogleAccess.error("Google Calendar", response))

    override suspend fun create(name: String, zone: String): String {
        val body = buildJsonObject { put("summary", name); put("timeZone", zone) }.body()
        return access.call(token, Request.Builder().url(url().build()).post(body).build()) {
            if (!it.isSuccessful) refuse(it)
            json.decodeFromString(Item.serializer(), it.body.string()).id
        }
    }

    override suspend fun exists(calendar: String): Boolean =
        access.call(token, Request.Builder().url(url(calendar).build()).build()) {
            if (!it.isSuccessful && it.code !in GONE) refuse(it)
            it.isSuccessful
        }

    override suspend fun put(calendar: String, id: String, event: JsonObject) {
        val replaced = access.call(token, Request.Builder().url(url(calendar, "events", id).build()).put(event.body()).build()) {
            if (!it.isSuccessful && it.code !in GONE) refuse(it)
            it.isSuccessful
        }
        if (replaced) return
        val new = JsonObject(event + ("id" to JsonPrimitive(id)))
        access.call(token, Request.Builder().url(url(calendar, "events").build()).post(new.body()).build()) {
            if (it.code in GONE) throw CalendarGoneException()
            if (!it.isSuccessful) refuse(it)
        }
    }

    override suspend fun delete(calendar: String, id: String) =
        access.call(token, Request.Builder().url(url(calendar, "events", id).build()).delete().build()) {
            if (!it.isSuccessful && it.code !in GONE) refuse(it)
        }

    override suspend fun ids(calendar: String): List<String> {
        val found = mutableListOf<String>()
        var page: String? = null
        do {
            val url = url(calendar, "events").addQueryParameter("maxResults", "2500")
                .addQueryParameter("fields", "nextPageToken,items(id)")
            page?.let { url.addQueryParameter("pageToken", it) }
            val part = access.call(token, Request.Builder().url(url.build()).build()) {
                if (it.code in GONE) throw CalendarGoneException()
                if (!it.isSuccessful) refuse(it)
                json.decodeFromString(Page.serializer(), it.body.string())
            }
            found += part.items.map { it.id }
            page = part.nextPageToken
        } while (page != null)
        return found
    }

    @Serializable private data class Item(val id: String = "")
    @Serializable private data class Page(val items: List<Item> = emptyList(), val nextPageToken: String? = null)

    private companion object {
        val GONE = listOf(404, 410)
    }
}
