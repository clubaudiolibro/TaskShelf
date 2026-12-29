/*
 * Derivato da DriveBackup.kt di FilmShelf e MyBorsello (clubaudiolibro, GPL-3.0-or-later).
 * Copyright (C) 2026 clubaudiolibro
 */

package it.clubaudiolibro.taskshelf.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

sealed interface Authorization {
    data class Granted(val token: String) : Authorization
    data class NeedsConsent(val intent: PendingIntent) : Authorization
    data class Failed(val reason: String) : Authorization
}

class UnauthorizedException : Exception()

/** Il permesso di Google per un solo ambito (Drive o Calendar) e le chiamate che lo usano. */
class GoogleAccess(private val app: Context, private val scope: String) {
    private val client get() = Identity.getAuthorizationClient(app)

    suspend fun authorize(): Authorization =
        try {
            val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(scope))).build()
            client.authorize(request).await().toAuthorization()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Authorization.Failed(describe(e))
        }

    fun consentResult(data: Intent?): Authorization =
        try {
            client.getAuthorizationResultFromIntent(data).toAuthorization()
        } catch (e: Exception) {
            Authorization.Failed(describe(e))
        }

    suspend fun <T> call(token: String, request: Request, block: (Response) -> T): T =
        withContext(Dispatchers.IO) {
            val authorized = request.newBuilder().header("Authorization", "Bearer $token").build()
            http.newCall(authorized).execute().use { response ->
                if (response.code == 401) throw UnauthorizedException()
                block(response)
            }
        }

    /** Un token che Google non accetta più: al prossimo tentativo se ne chiede uno nuovo. */
    suspend fun clearToken(token: String) {
        try {
            client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    companion object {
        private val http by lazy { OkHttpClient() }
        const val CONSENT_AGAIN = "Google chiede di nuovo il permesso: spegni e riaccendi l'interruttore"

        /** Le parole di Google per un rifiuto, ad esempio un'API non attivata nel progetto. */
        fun error(service: String, response: Response): String {
            val text = runCatching { response.body.string() }.getOrDefault("")
            val message = Regex("\"message\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1)
            return "$service ha risposto ${response.code}" + (message?.let { ": $it" } ?: "")
        }
    }
}

private fun AuthorizationResult.toAuthorization(): Authorization {
    val consent = pendingIntent
    val token = accessToken
    return when {
        hasResolution() && consent != null -> Authorization.NeedsConsent(consent)
        token != null -> Authorization.Granted(token)
        else -> Authorization.Failed("Google non ha dato il permesso")
    }
}

/** I codici di errore di Google in parole; 10 vuol dire che l'app non è registrata come serve. */
private fun describe(e: Exception): String {
    val api = e as? ApiException
    return when (api?.statusCode) {
        10 -> "Google non riconosce l'app (errore 10): controlla nome pacchetto e SHA-1 nel client OAuth Android"
        16 -> "Collegamento annullato"
        7 -> "Nessuna connessione a internet"
        null -> "Errore: ${e.javaClass.simpleName}${e.message?.let { " – $it" } ?: ""}"
        else -> "Errore Google ${api.statusCode}${api.message?.let { " – $it" } ?: ""}"
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
