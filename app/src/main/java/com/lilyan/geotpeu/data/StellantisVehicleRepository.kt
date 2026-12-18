package com.lilyan.geotpeu.data

import com.lilyan.geotpeu.BuildConfig
import com.lilyan.geotpeu.domain.RefreshError
import com.lilyan.geotpeu.domain.VehicleInfo
import com.lilyan.geotpeu.domain.VehicleRepository
import com.lilyan.geotpeu.domain.VehicleSnapshot
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.io.InterruptedIOException
import java.net.UnknownHostException
import java.time.Instant

class StellantisVehicleRepository(
    private val api: ConnectedCarApi,
    private val store: SessionStore,
    private val pictures: VehiclePictureStore,
    private val json: Json,
    /** Appelé après chaque nouvel état valide, avec l'état précédent (notifications de charge). */
    private val onNewSnapshot: suspend (previous: VehicleSnapshot?, current: VehicleSnapshot) -> Unit = { _, _ -> },
) : VehicleRepository {

    // Le fichier photo n'est pas observable : on réémet quand la session change (fin de téléchargement incluse).
    private val pictureVersion = MutableStateFlow(0)

    override val vehicle: Flow<VehicleInfo?> = combine(store.session, pictureVersion) { s, _ ->
        val config = s.config ?: return@combine null
        if (s.vehicleId == null) return@combine null
        VehicleInfo(
            name = s.vehicleNickname?.takeIf { it.isNotBlank() }
                ?: s.vehicleName?.takeIf { it.isNotBlank() && it != "unknown" }
                ?: config.brand.label,
            brand = s.vehicleBrand?.takeIf { it.isNotBlank() } ?: config.brand.label,
            picturePath = pictures.file.takeIf { it.exists() }?.path,
        )
    }

    override val lastKnown: Flow<VehicleSnapshot?> = store.lastStatus.map { cached ->
        cached?.let {
            runCatching {
                json.decodeFromString<StatusDto>(it.json).toSnapshot(Instant.ofEpochSecond(it.fetchedAtEpochSec))
            }.getOrNull()
        }
    }

    override suspend fun rename(name: String?) {
        store.update { it.copy(vehicleNickname = name?.trim()?.takeIf { n -> n.isNotEmpty() }?.take(40)) }
    }

    private val lock = Mutex()
    private var inFlight: CompletableDeferred<Result<VehicleSnapshot>>? = null

    /** Single-flight : si un refresh tourne déjà, on attend son résultat au lieu d'en lancer un 2e. */
    override suspend fun refresh(): Result<VehicleSnapshot> {
        val pausedUntil = Instant.ofEpochSecond(store.current().pausedUntilEpochSec)
        if (Instant.now() < pausedUntil) return Result.failure(RefreshError.RateLimited(pausedUntil))
        val (deferred, owner) = lock.withLock {
            inFlight?.let { it to false } ?: CompletableDeferred<Result<VehicleSnapshot>>().also { inFlight = it } to true
        }
        if (!owner) return deferred.await()
        val result = try {
            Result.success(withTimeout(TOTAL_TIMEOUT_MS) { doRefresh() })
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) Result.failure(RefreshError.Timeout(e))
            else {
                lock.withLock { inFlight = null }
                deferred.complete(Result.failure(RefreshError.Unexpected(e)))
                throw e
            }
        } catch (e: Throwable) {
            Result.failure(e.toRefreshError())
        }.recoverRateLimit()
        lock.withLock { inFlight = null }
        deferred.complete(result)
        return result
    }

    private suspend fun doRefresh(): VehicleSnapshot {
        val session = store.current()
        if (!session.isLoggedIn) throw RefreshError.NotAuthenticated("Pas connecté")
        if (session.pictureRule != PICTURE_RULE) pictures.clear() // ancienne règle : photo à refaire
        val pictureMissing = !pictures.file.exists() || session.pictureRule != PICTURE_RULE
        val resolvedLongAgo = Instant.now().epochSecond - session.vehicleResolvedAtEpochSec > VEHICLE_RECHECK_SEC
        val vehicleId = session.vehicleId
            ?.takeIf {
                session.vehicleName != null && session.vehicleVin != null && session.pictureRule == PICTURE_RULE &&
                    !(pictureMissing && resolvedLongAgo)
            }
            ?: resolveVehicle()
        val raw = api.statusJson(vehicleId)
        val now = Instant.now()
        // On valide le mapping AVANT d'écraser le cache : une réponse cassée ne remplace pas une bonne.
        val snapshot = json.decodeFromString<StatusDto>(raw).toSnapshot(now)
        val previous = lastKnown.first()
        store.saveLastStatus(CachedStatus(raw, now.epochSecond))
        runCatching { onNewSnapshot(previous, snapshot) } // une notification ratée ne fait pas échouer le refresh
        // Photo : jamais bloquante pour le statut, bornée dans le temps, réessayée au refresh suivant.
        if (!pictures.file.exists()) {
            val s = store.current()
            withTimeoutOrNull(PICTURE_TIMEOUT_MS) {
                exteriorViewsFirst(s.vehiclePictureUrls.ifEmpty { listOfNotNull(s.vehiclePictureUrl) })
                    .any { pictures.ensure(it) }
            }
            pictureVersion.update { it + 1 }
        }
        return snapshot
    }

    /** Premier véhicule du compte, avec son nom, sa marque et sa photo officielle. */
    private suspend fun resolveVehicle(): String {
        val v = api.vehicles().firstOrNull()
            ?: throw RefreshError.Unexpected(IllegalStateException("Aucun véhicule sur ce compte"))
        if (BuildConfig.DEBUG) v.pictures.forEachIndexed { i, url ->
            // Paramètres des rendus, VIN masqué : pour savoir quelles vues sont extérieures.
            val q = url.toHttpUrlOrNull()?.let { u ->
                u.queryParameterNames.joinToString("&") { k ->
                    val value = u.queryParameter(k).orEmpty()
                    "$k=" + if (value.length == 17 && value.all { it.isLetterOrDigit() }) "<vin>" else value
                }
            }
            android.util.Log.w("Geotpeu", "picture[$i] ${url.toHttpUrlOrNull()?.encodedPath} ?$q")
        }
        store.update {
            it.copy(
                vehicleId = v.id,
                vehicleVin = v.vin,
                vehicleName = v.label.orEmpty(),
                vehicleBrand = v.brand,
                vehiclePictureUrl = v.pictures.firstOrNull(),
                vehiclePictureUrls = v.pictures,
                vehicleResolvedAtEpochSec = Instant.now().epochSecond,
                pictureRule = PICTURE_RULE,
            )
        }
        return v.id
    }

    /** 503/429 : on arme la pause, que tous les appelants (appli, widget, worker) respectent. */
    private suspend fun Result<VehicleSnapshot>.recoverRateLimit(): Result<VehicleSnapshot> {
        val code = (exceptionOrNull() as? RefreshError.Server)?.code
        if (code != 503 && code != 429) return this
        // ponytail: pause fixe d'1 h, backoff exponentiel si les blocages durent plus longtemps.
        val until = Instant.now().plus(RATE_LIMIT_PAUSE)
        store.update { it.copy(pausedUntilEpochSec = until.epochSecond) }
        return Result.failure(RefreshError.RateLimited(until))
    }

    private fun Throwable.toRefreshError(): RefreshError = when (this) {
        is RefreshError -> this
        is UnknownHostException -> RefreshError.Offline(this)
        is InterruptedIOException -> RefreshError.Timeout(this) // inclut SocketTimeoutException
        is IOException -> RefreshError.Offline(this)
        is SerializationException -> RefreshError.Unexpected(this)
        else -> RefreshError.Unexpected(this)
    }

    private companion object {
        /** Plafond absolu d'un refresh complet (token + véhicule + statut). */
        const val TOTAL_TIMEOUT_MS = 25_000L
        const val PICTURE_TIMEOUT_MS = 8_000L
        const val VEHICLE_RECHECK_SEC = 24 * 3600L
        const val PICTURE_RULE = 2
        val RATE_LIMIT_PAUSE: java.time.Duration = java.time.Duration.ofHours(1)
    }
}
