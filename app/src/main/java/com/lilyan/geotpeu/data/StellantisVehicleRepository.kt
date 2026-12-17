package com.lilyan.geotpeu.data

import com.lilyan.geotpeu.domain.RefreshError
import com.lilyan.geotpeu.domain.VehicleRepository
import com.lilyan.geotpeu.domain.VehicleSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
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
    private val json: Json,
) : VehicleRepository {

    override val lastKnown: Flow<VehicleSnapshot?> = store.lastStatus.map { cached ->
        cached?.let {
            runCatching {
                json.decodeFromString<StatusDto>(it.json).toSnapshot(Instant.ofEpochSecond(it.fetchedAtEpochSec))
            }.getOrNull()
        }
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
        val vehicleId = session.vehicleId ?: resolveVehicleId()
        val raw = api.statusJson(vehicleId)
        val now = Instant.now()
        // On valide le mapping AVANT d'écraser le cache : une réponse cassée ne remplace pas une bonne.
        val snapshot = json.decodeFromString<StatusDto>(raw).toSnapshot(now)
        store.saveLastStatus(CachedStatus(raw, now.epochSecond))
        return snapshot
    }

    /** Premier véhicule du compte. Suffisant tant qu'il n'y a qu'une e-208. */
    private suspend fun resolveVehicleId(): String {
        val id = api.vehicles().firstOrNull()?.id
            ?: throw RefreshError.Unexpected(IllegalStateException("Aucun véhicule sur ce compte"))
        store.update { it.copy(vehicleId = id) }
        return id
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
        val RATE_LIMIT_PAUSE: java.time.Duration = java.time.Duration.ofHours(1)
    }
}
