package com.lilyan.geotpeu.data

import android.util.Log
import com.lilyan.geotpeu.BuildConfig
import com.lilyan.geotpeu.domain.RefreshError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

private const val TAG = "Geotpeu"

/** Client minimal de l'API Connected Car v4. */
class ConnectedCarApi(
    private val auth: StellantisAuth,
    private val store: SessionStore,
    private val http: OkHttpClient,
    private val json: Json,
) {
    suspend fun vehicles(): List<VehicleDto> =
        get<VehiclesDto>("/user/vehicles").embedded?.vehicles.orEmpty()

    /** JSON brut du statut : c'est lui qu'on met en cache, le mapping se fait à la lecture. */
    suspend fun statusJson(vehicleId: String): String = getRaw("/user/vehicles/$vehicleId/status")

    private suspend inline fun <reified T> get(path: String): T = json.decodeFromString(getRaw(path))

    private suspend fun getRaw(path: String): String =
        call(path, forceRefresh = false)
            ?: call(path, forceRefresh = true) // 401 : on retente une fois avec un token neuf
            ?: throw RefreshError.NotAuthenticated("API a refusé le token : reconnecte-toi")

    /** Renvoie le corps, ou null sur 401. */
    private suspend fun call(path: String, forceRefresh: Boolean): String? {
        val token = auth.validAccessToken(forceRefresh)
        val config = store.current().config ?: throw RefreshError.NotAuthenticated("Pas configuré")
        return withContext(Dispatchers.IO) {
            val url = (StellantisEndpoints.API_BASE + path).toHttpUrl().newBuilder()
                .addQueryParameter("client_id", config.clientId)
                .build()
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .header("x-introspect-realm", config.brand.realm)
                .header("Accept", "application/hal+json")
                .get()
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    // Sans le token ni la query : juste de quoi diagnostiquer via adb logcat.
                    Log.w(TAG, "$path → ${response.code} ${response.body?.string().orEmpty().take(500)}")
                }
                when {
                    response.code == 401 -> null
                    !response.isSuccessful -> throw RefreshError.Server(response.code)
                    else -> response.body?.string().orEmpty().also { body ->
                        // Debug seulement : la forme du JSON (champs et types, aucune valeur) pour ajuster le mapping.
                        if (BuildConfig.DEBUG) runCatching {
                            Log.w(TAG, "$path shape: ${jsonShape(json.parseToJsonElement(body))}")
                        }
                    }
                }
            }
        }
    }
}

/** Structure d'un JSON sans ses valeurs : {"a":"num","b":[{"c":"str"}]}. Ne fuit ni position ni VIN. */
internal fun jsonShape(e: JsonElement): String = when (e) {
    is JsonObject -> e.entries.joinToString(",", "{", "}") { (k, v) -> "\"$k\":${jsonShape(v)}" }
    is JsonArray -> if (e.isEmpty()) "[]" else "[${jsonShape(e.first())}]×${e.size}"
    is JsonPrimitive -> when {
        e is kotlinx.serialization.json.JsonNull -> "null"
        e.isString -> "str"
        e.content == "true" || e.content == "false" -> "bool"
        else -> "num"
    }
}
