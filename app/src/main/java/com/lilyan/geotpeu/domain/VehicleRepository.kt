package com.lilyan.geotpeu.domain

import kotlinx.coroutines.flow.Flow

interface VehicleRepository {
    /** Dernier état connu, en cache local. Ne fait aucun appel réseau. */
    val lastKnown: Flow<ChargeState?>

    /** Interroge la voiture et met le cache à jour. */
    suspend fun refresh(): Result<ChargeState>
}

/** Erreur fonctionnelle : il faut (re)faire le login Stellantis. */
class NotAuthenticatedException(message: String) : Exception(message)
