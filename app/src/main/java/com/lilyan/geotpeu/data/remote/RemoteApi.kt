package com.lilyan.geotpeu.data.remote

import com.lilyan.geotpeu.data.SessionStore
import com.lilyan.geotpeu.data.StellantisAuth
import com.lilyan.geotpeu.domain.CommandError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
data class MqttTokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long = 890,
)

/**
 * Appels HTTP du canal de commandes (hors MQTT) : identifiant client, envoi du SMS d'activation,
 * tokens MQTT (mot de passe = code OTP, ou refresh_token). D'après psa_car_controller et HA.
 */
class RemoteApi(
    private val auth: StellantisAuth,
    private val store: SessionStore,
    private val http: OkHttpClient,
    private val json: Json,
) {
    /** Identifiant client MQTT (« AP-… » pour Peugeot), via les associations voiture/compte. */
    suspend fun customerId(): String {
        val body = call("GET", "$BASE/applications/cvs/v4/mauv/car-associations", null, withLocale = true)
        val first = (json.parseToJsonElement(body) as? JsonArray)?.firstOrNull() as? JsonObject
        return first?.get("customer")?.jsonPrimitive?.content
            ?: throw CommandError.Missing("Compte sans identifiant client : commandes indisponibles")
    }

    /** Stellantis envoie un code par SMS au numéro du compte. */
    suspend fun requestSms() {
        call("POST", "$BASE/applications/cvs/v4/mobile/smsCode", "")
    }

    suspend fun tokenWithOtp(otp: String): MqttTokenResponse =
        json.decodeFromString(call("POST", TOKEN_URL, """{"grant_type":"password","password":"$otp"}"""))

    /** null si le refresh_token n'est plus accepté (il faut alors un nouveau code OTP). */
    suspend fun refreshToken(refreshToken: String): MqttTokenResponse? = runCatching {
        json.decodeFromString<MqttTokenResponse>(
            call("POST", TOKEN_URL, """{"grant_type":"refresh_token","refresh_token":"$refreshToken"}""")
        )
    }.getOrNull()

    private suspend fun call(method: String, url: String, body: String?, withLocale: Boolean = false): String {
        val token = auth.validAccessToken()
        val config = store.current().config ?: throw CommandError.NotActivated()
        return withContext(Dispatchers.IO) {
            val u = url.toHttpUrl().newBuilder().addQueryParameter("client_id", config.clientId).apply {
                if (withLocale) addQueryParameter("locale", "${config.countryCode.lowercase()}_${config.countryCode.uppercase()}")
            }.build()
            val request = Request.Builder().url(u)
                .header("Authorization", "Bearer $token")
                .header("x-introspect-realm", config.brand.realm)
                .header("Accept", "application/hal+json")
                .header("User-Agent", "okhttp/4.8.0")
                .header("x-transaction-id", "1234")
                .method(method, body?.toRequestBody("application/json".toMediaType()))
                .build()
            http.newCall(request).execute().use { r ->
                val text = r.body?.string().orEmpty()
                if (!r.isSuccessful) throw CommandError.Network("Stellantis a répondu ${r.code}")
                text
            }
        }
    }

    private companion object {
        const val BASE = "https://api.groupe-psa.com"
        const val TOKEN_URL = "$BASE/connectedcar/v4/virtualkey/remoteaccess/token"
    }
}

/** Transport réel du jeton OTP : GET https://otp.mpsa.com/iwws/MAC. */
class HttpOtpTransport(private val http: OkHttpClient) : OtpTransport {
    override suspend fun get(params: Map<String, String>): String = withContext(Dispatchers.IO) {
        val url = "https://otp.mpsa.com/iwws/MAC".toHttpUrl().newBuilder().apply {
            params.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
        val request = Request.Builder().url(url)
            .header("User-Agent", "Dalvik/2.1.0 (Linux; U; Android 8.0.0; Android SDK built for x86_64 Build/OSR1.180418.004)")
            .build()
        http.newCall(request).execute().use { it.body?.string().orEmpty() }
    }
}
