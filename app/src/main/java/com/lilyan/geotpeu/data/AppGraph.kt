package com.lilyan.geotpeu.data

import android.content.Context
import com.lilyan.geotpeu.domain.ControlNotAvailable
import com.lilyan.geotpeu.domain.VehicleControl
import com.lilyan.geotpeu.domain.VehicleRepository
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** DI à la main : un seul graphe pour l'appli, le widget et le worker. */
class AppGraph private constructor(context: Context) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }

    /** Timeouts courts et un plafond par appel : jamais de chargement infini. */
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    val store = SessionStore(context.applicationContext, json = json)
    val auth = StellantisAuth(store, http, json)
    val brandApp = BrandAppCredentials(context.applicationContext, json)
    private val api = ConnectedCarApi(auth, store, http, json)
    val pictures = VehiclePictureStore(context.applicationContext, http)
    val notifier = ChargeNotifier(context.applicationContext, store)
    val repository: VehicleRepository = StellantisVehicleRepository(api, store, pictures, json, notifier::onNewSnapshot)
    val control: VehicleControl = ControlNotAvailable

    companion object {
        @Volatile private var instance: AppGraph? = null
        fun get(context: Context): AppGraph =
            instance ?: synchronized(this) {
                instance ?: AppGraph(context.applicationContext).also { instance = it }
            }
    }
}
