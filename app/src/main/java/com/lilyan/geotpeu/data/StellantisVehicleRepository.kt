package com.lilyan.geotpeu.data

import com.lilyan.geotpeu.domain.ChargeState
import com.lilyan.geotpeu.domain.NotAuthenticatedException
import com.lilyan.geotpeu.domain.VehicleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class StellantisVehicleRepository(
    private val api: ConnectedCarApi,
    private val store: SessionStore,
) : VehicleRepository {

    override val lastKnown: Flow<ChargeState?> = store.lastState.map { it?.toDomain() }

    override suspend fun refresh(): Result<ChargeState> = runCatching {
        val session = store.current()
        if (!session.isLoggedIn) throw NotAuthenticatedException("Pas connecté")
        val vehicleId = session.vehicleId ?: resolveVehicleId()
        val state = api.status(vehicleId).toChargeState()
        store.saveLastState(state.toCached())
        state
    }

    /** Premier véhicule du compte. Suffisant tant qu'il n'y a qu'une e-208. */
    private suspend fun resolveVehicleId(): String {
        val id = api.vehicles().firstOrNull()?.id
            ?: throw IllegalStateException("Aucun véhicule sur ce compte")
        store.update { it.copy(vehicleId = id) }
        return id
    }
}
