package com.lilyan.geotpeu.domain

import kotlinx.coroutines.flow.Flow

interface VehicleRepository {
    /** Dernier état connu, en cache local. Ne fait aucun appel réseau, répond tout de suite. */
    val lastKnown: Flow<VehicleSnapshot?>

    /** Nom, marque et photo du véhicule. Null avant le premier refresh réussi. */
    val vehicle: Flow<VehicleInfo?>

    /** Nom affiché choisi par l'utilisateur ; null ou vide revient au nom fourni par l'API ou à la marque. */
    suspend fun rename(name: String?)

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

    /**
     * Stellantis bride le compte (503/429, partagé avec MyPeugeot) : plus aucun appel avant [until],
     * pour ne pas prolonger le blocage.
     */
    class RateLimited(val until: java.time.Instant) : RefreshError("Limite Stellantis atteinte")

    /** Erreur HTTP côté Stellantis. */
    class Server(val code: Int) : RefreshError("Erreur Stellantis ($code)")

    /** Réponse illisible ou cas imprévu. */
    class Unexpected(cause: Throwable) : RefreshError(cause.message ?: "Erreur inattendue", cause)
}
