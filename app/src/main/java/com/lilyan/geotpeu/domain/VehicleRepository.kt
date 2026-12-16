package com.lilyan.geotpeu.domain

import kotlinx.coroutines.flow.Flow

interface VehicleRepository {
    /** Dernier état connu, en cache local. Ne fait aucun appel réseau, répond tout de suite. */
    val lastKnown: Flow<VehicleSnapshot?>

    /**
     * Interroge la voiture et met le cache à jour.
     * Borné dans le temps : se termine toujours, en succès ou en [RefreshError].
     * Les appels concurrents sont fusionnés en un seul.
     */
    suspend fun refresh(): Result<VehicleSnapshot>
}

/** Échecs possibles d'un refresh, avec de quoi afficher un message clair. */
sealed class RefreshError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** Pas de réseau ou serveur injoignable. */
    class Offline(cause: Throwable? = null) : RefreshError("Pas de connexion", cause)

    /** Le serveur n'a pas répondu à temps. */
    class Timeout(cause: Throwable? = null) : RefreshError("Stellantis ne répond pas", cause)

    /** Il faut refaire le login. */
    class NotAuthenticated(detail: String) : RefreshError(detail)

    /** Erreur HTTP côté Stellantis. */
    class Server(val code: Int) : RefreshError("Erreur Stellantis ($code)")

    /** Réponse illisible ou cas imprévu. */
    class Unexpected(cause: Throwable) : RefreshError(cause.message ?: "Erreur inattendue", cause)
}
