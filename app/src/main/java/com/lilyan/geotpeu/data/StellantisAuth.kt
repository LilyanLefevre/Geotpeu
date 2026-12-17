package com.lilyan.geotpeu.data

import android.net.Uri
import android.util.Base64
import com.lilyan.geotpeu.domain.RefreshError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant

@Serializable
private data class TokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long = 3600,
)

/**
 * OAuth2 "authorization code + PKCE" auprès de l'IDP de la marque,
 * puis refresh_token pour la suite.
 */
class StellantisAuth(
    private val store: SessionStore,
    private val http: OkHttpClient,
    private val json: Json,
) {
    private val refreshMutex = Mutex()

    /** Étape 1 : prépare le PKCE et renvoie l'URL de login à ouvrir dans le navigateur. */
    suspend fun startLogin(config: StellantisConfig): Uri {
        val verifier = randomUrlSafe(64)
        val state = randomUrlSafe(16)
        store.update { it.copy(config = config, pkceVerifier = verifier, pkceState = state) }
        return Uri.parse(config.brand.authorizeUrl).buildUpon()
            .appendQueryParameter("client_id", config.clientId)
            .appendQueryParameter("redirect_uri", config.redirectUri)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", StellantisEndpoints.SCOPE)
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge", challengeOf(verifier))
            .appendQueryParameter("code_challenge_method", "S256")
            .build()
    }

    /** Étape 2 : échange le code (récupéré via la redirection ou collé à la main). */
    suspend fun completeLogin(code: String) {
        val session = store.current()
        val config = session.config ?: throw RefreshError.NotAuthenticated("Config manquante")
        val verifier = session.pkceVerifier ?: throw RefreshError.NotAuthenticated("Login non démarré")
        val token = tokenRequest(
            config,
            FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("code", code.trim())
                .add("redirect_uri", config.redirectUri)
                .add("code_verifier", verifier)
                .build(),
        )
        store.update {
            it.copy(
                pkceVerifier = null,
                pkceState = null,
                refreshToken = token.refreshToken ?: throw IllegalStateException("Pas de refresh_token"),
                accessToken = token.accessToken,
                accessExpiresAtEpochSec = Instant.now().epochSecond + token.expiresIn,
                vehicleId = null,
                vehicleName = null,
            )
        }
    }

    /** Renvoie un access token valide, en le rafraîchissant si besoin. */
    suspend fun validAccessToken(forceRefresh: Boolean = false): String = refreshMutex.withLock {
        val session = store.current()
        val margin = 60
        if (!forceRefresh && session.accessToken != null &&
            session.accessExpiresAtEpochSec - margin > Instant.now().epochSecond
        ) {
            return session.accessToken
        }
        val config = session.config ?: throw RefreshError.NotAuthenticated("Pas configuré")
        val refresh = session.refreshToken ?: throw RefreshError.NotAuthenticated("Pas connecté")
        val token = tokenRequest(
            config,
            FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("scope", StellantisEndpoints.SCOPE)
                .add("refresh_token", refresh)
                .build(),
        )
        store.update {
            it.copy(
                accessToken = token.accessToken,
                // L'IDP peut faire tourner le refresh token : on garde le nouveau s'il y en a un.
                refreshToken = token.refreshToken ?: it.refreshToken,
                accessExpiresAtEpochSec = Instant.now().epochSecond + token.expiresIn,
            )
        }
        token.accessToken
    }

    private suspend fun tokenRequest(config: StellantisConfig, body: FormBody): TokenResponse =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(config.brand.tokenUrl)
                .header("Authorization", Credentials.basic(config.clientId, config.clientSecret))
                .post(body)
                .build()
            http.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                when {
                    response.isSuccessful -> json.decodeFromString<TokenResponse>(text)
                    response.code in 400..401 ->
                        throw RefreshError.NotAuthenticated("IDP a refusé (${response.code}) : reconnecte-toi")
                    else -> throw RefreshError.Server(response.code)
                }
            }
        }

    private fun randomUrlSafe(bytes: Int): String {
        val buf = ByteArray(bytes).also { SecureRandom().nextBytes(it) }
        return Base64.encodeToString(buf, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun challengeOf(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
}
