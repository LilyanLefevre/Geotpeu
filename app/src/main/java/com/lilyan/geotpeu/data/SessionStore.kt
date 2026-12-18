package com.lilyan.geotpeu.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "geotpeu")

/** Tout ce qui est sensible (secret, tokens) vit ici, chiffré. */
@Serializable
data class Session(
    val config: StellantisConfig? = null,
    val pkceVerifier: String? = null,
    val pkceState: String? = null,
    val refreshToken: String? = null,
    val accessToken: String? = null,
    val accessExpiresAtEpochSec: Long = 0,
    val vehicleId: String? = null,
    val vehicleName: String? = null,
    /** Nom choisi par l'utilisateur : l'API ne donne souvent pas le modèle. */
    val vehicleNickname: String? = null,
    val vehicleBrand: String? = null,
    val vehiclePictureUrl: String? = null,
    /** Toutes les vues proposées : certaines renvoient 404 côté Stellantis, on essaie la suivante. */
    val vehiclePictureUrls: List<String> = emptyList(),
    /** Dernière lecture de /user/vehicles : relue au plus une fois par jour tant que la photo manque. */
    val vehicleResolvedAtEpochSec: Long = 0,
    /** Version de la règle de choix de la photo : la changer force une relecture et un nouveau téléchargement. */
    val pictureRule: Int = 0,
    /** Pause après un 503/429 : aucun appel API avant cette date. */
    val pausedUntilEpochSec: Long = 0,
    /** Notifications « charge à 80 % » et « charge terminée ». */
    val chargeNotifications: Boolean = false,
) {
    val isLoggedIn: Boolean get() = config != null && refreshToken != null
}

class SessionStore(
    private val context: Context,
    private val cipher: KeystoreCipher = KeystoreCipher(),
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    private val sessionKey = stringPreferencesKey("session")
    private val lastStateKey = stringPreferencesKey("last_status")

    val session: Flow<Session> = context.dataStore.data.map { prefs ->
        prefs[sessionKey]
            ?.let { runCatching { json.decodeFromString<Session>(cipher.decrypt(it)) }.getOrNull() }
            ?: Session()
    }

    suspend fun current(): Session = session.first()

    suspend fun update(transform: (Session) -> Session) {
        context.dataStore.edit { prefs ->
            val old = prefs[sessionKey]
                ?.let { runCatching { json.decodeFromString<Session>(cipher.decrypt(it)) }.getOrNull() }
                ?: Session()
            prefs[sessionKey] = cipher.encrypt(json.encodeToString(transform(old)))
        }
    }

    suspend fun clear() {
        context.dataStore.edit { it.clear() }
    }

    /**
     * Dernier statut brut de l'API. Chiffré aussi, car il contient la position de la voiture.
     */
    val lastStatus: Flow<CachedStatus?> = context.dataStore.data.map { prefs ->
        prefs[lastStateKey]?.let {
            runCatching { json.decodeFromString<CachedStatus>(cipher.decrypt(it)) }.getOrNull()
        }
    }

    suspend fun saveLastStatus(status: CachedStatus) {
        context.dataStore.edit { it[lastStateKey] = cipher.encrypt(json.encodeToString(status)) }
    }
}

@Serializable
data class CachedStatus(val json: String, val fetchedAtEpochSec: Long)
