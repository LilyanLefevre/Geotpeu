package com.lilyan.geotpeu.data

import com.lilyan.geotpeu.domain.NotAuthenticatedException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

// --- DTO : seulement les champs utiles, le reste est ignoré ---

@Serializable
data class VehiclesDto(@SerialName("_embedded") val embedded: Embedded? = null) {
    @Serializable
    data class Embedded(val vehicles: List<VehicleDto> = emptyList())
}

@Serializable
data class VehicleDto(val id: String, val vin: String? = null)

@Serializable
data class StatusDto(val energy: List<EnergyDto> = emptyList())

@Serializable
data class EnergyDto(
    val type: String? = null,
    val level: Double? = null,
    val autonomy: Double? = null,
    val updatedAt: String? = null,
    val charging: ChargingDto? = null,
)

@Serializable
data class ChargingDto(
    val plugged: Boolean? = null,
    val status: String? = null,
    val remainingTime: String? = null,
    val chargingRate: Int? = null,
    val chargingMode: String? = null,
)

/** Client minimal de l'API Connected Car v4. */
class ConnectedCarApi(
    private val auth: StellantisAuth,
    private val store: SessionStore,
    private val http: OkHttpClient,
    private val json: Json,
) {
    suspend fun vehicles(): List<VehicleDto> =
        get<VehiclesDto>("/user/vehicles").embedded?.vehicles.orEmpty()

    suspend fun status(vehicleId: String): StatusDto =
        get("/user/vehicles/$vehicleId/status")

    private suspend inline fun <reified T> get(path: String): T {
        val text = call(path, forceRefresh = false)
            ?: call(path, forceRefresh = true) // 401 : on retente une fois avec un token neuf
            ?: throw NotAuthenticatedException("API a refusé le token : reconnecte-toi")
        return json.decodeFromString(text)
    }

    /** Renvoie le corps, ou null sur 401. */
    private suspend fun call(path: String, forceRefresh: Boolean): String? {
        val token = auth.validAccessToken(forceRefresh)
        val config = store.current().config ?: throw NotAuthenticatedException("Pas configuré")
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
                when {
                    response.code == 401 -> null
                    !response.isSuccessful -> throw IllegalStateException("API HTTP ${response.code}")
                    else -> response.body?.string().orEmpty()
                }
            }
        }
    }
}
