package com.lilyan.geotpeu.domain

import kotlinx.coroutines.flow.Flow
import java.time.LocalTime

/**
 * Commandes à distance. Elles passent par le canal MQTT Stellantis (distinct de l'API de lecture),
 * après une activation unique : code reçu par SMS + code PIN de l'appli officielle.
 */
sealed interface VehicleCommand {
    data object StartClimate : VehicleCommand
    data object StopClimate : VehicleCommand
    /** Charge immédiate. */
    data object StartCharge : VehicleCommand
    /** Repasse en charge différée (à l'heure programmée) : c'est ainsi que l'API « arrête » une charge. */
    data object StopCharge : VehicleCommand
    /** Programme la charge différée à cette heure. */
    data class ScheduleCharge(val at: LocalTime) : VehicleCommand
    data object Lock : VehicleCommand
    data object Unlock : VehicleCommand
    data object Horn : VehicleCommand
    data object Lights : VehicleCommand
    /** Réveille la voiture pour qu'elle remonte un état frais. */
    data object WakeUp : VehicleCommand
}

/** Où en est l'activation des commandes à distance. */
sealed interface RemoteStatus {
    data object NotActivated : RemoteStatus
    /** Le SMS est parti : on attend le code et le PIN. */
    data object AwaitingSmsCode : RemoteStatus
    data object Ready : RemoteStatus
}

/** Étapes visibles d'une commande, pour un retour honnête pendant l'attente. */
sealed interface CommandProgress {
    /** Partie vers Stellantis. */
    data object Sent : CommandProgress
    /** La voiture dormait : Stellantis la réveille (souvent 10 à 60 s). */
    data object WakingUp : CommandProgress
}

/** Échecs possibles d'une commande, avec un message clair. */
sealed class CommandError(message: String) : Exception(message) {
    class NotActivated : CommandError("Commandes à distance pas encore activées")
    class Refused(reason: String) : CommandError(reason)
    class NoAnswer : CommandError("La voiture n'a pas répondu à temps")
    class Network(detail: String) : CommandError(detail)
    /** Garde-fou : Stellantis limite les codes OTP (6 par jour). */
    class OtpQuotaReached : CommandError("Trop de connexions aujourd'hui, réessaie demain")
    class Missing(detail: String) : CommandError(detail)
}

interface VehicleControl {
    val status: Flow<RemoteStatus>

    /** Étape 1 de l'activation : Stellantis envoie un code par SMS au numéro du compte. */
    suspend fun requestActivationSms(): Result<Unit>

    /** Étape 2 : code SMS + PIN de l'appli officielle. */
    suspend fun activate(smsCode: String, pin: String): Result<Unit>

    /** Envoie une commande et attend la réponse de la voiture (bornée dans le temps). */
    suspend fun send(command: VehicleCommand, progress: (CommandProgress) -> Unit = {}): Result<Unit>

    /** Oublie l'activation (jeton OTP, PIN, tokens MQTT). */
    suspend fun deactivate()
}
