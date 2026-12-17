package com.lilyan.geotpeu.data

import android.util.Log
import com.lilyan.geotpeu.domain.RefreshError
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
data class StatusDto(
    val energy: List<EnergyDto> = emptyList(),
    val preconditioning: PreconditioningDto? = null,
    val doorsState: DoorsStateDto? = null,
    val odometer: OdometerDto? = null,
    val environment: EnvironmentDto? = null,
    val battery: AuxBatteryDto? = null,
    val kinetic: KineticDto? = null,
    val lastPosition: PositionDto? = null,
)

@Serializable
data class AuxBatteryDto(val voltage: Double? = null)

@Serializable
data class KineticDto(val moving: Boolean? = null)

@Serializable
data class PositionDto(val geometry: GeometryDto? = null)

@Serializable
data class GeometryDto(val coordinates: List<Double> = emptyList())

@Serializable
data class TractionBatteryDto(val capacity: Double? = null, val health: BatteryHealthDto? = null)

@Serializable
data class BatteryHealthDto(val capacity: Double? = null, val resistance: Double? = null)

@Serializable
data class PreconditioningDto(val airConditioning: AirConditioningDto? = null)

@Serializable
data class AirConditioningDto(val status: String? = null, val failureCause: String? = null)

@Serializable
data class DoorsStateDto(
    val lockedState: List<String> = emptyList(),
    val opening: List<DoorOpeningDto> = emptyList(),
)

@Serializable
data class DoorOpeningDto(val identifier: String? = null, val state: String? = null)

@Serializable
data class OdometerDto(val mileage: Double? = null)

@Serializable
data class EnvironmentDto(val air: AirDto? = null)

@Serializable
data class AirDto(val temp: Double? = null)

@Serializable
data class EnergyDto(
    val type: String? = null,
    val level: Double? = null,
    val autonomy: Double? = null,
    val updatedAt: String? = null,
    val charging: ChargingDto? = null,
    val battery: TractionBatteryDto? = null,
)

@Serializable
data class ChargingDto(
    val plugged: Boolean? = null,
    val status: String? = null,
    val remainingTime: String? = null,
    val chargingRate: Int? = null,
    val chargingMode: String? = null,
)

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
                    else -> response.body?.string().orEmpty()
                }
            }
        }
    }
}
