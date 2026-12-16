package com.lilyan.geotpeu.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Commandes à distance. Passent par le canal MQTT Stellantis, distinct de l'API de lecture. */
sealed interface VehicleCommand {
    data object StartCharge : VehicleCommand
    data object StopCharge : VehicleCommand
    data class ChargeLimit(val percent: Int) : VehicleCommand
    data object StartClimate : VehicleCommand
    data object StopClimate : VehicleCommand
    data object Lock : VehicleCommand
    data object Unlock : VehicleCommand
    data object Horn : VehicleCommand
    data object Lights : VehicleCommand
    /** Réveille la voiture pour qu'elle remonte un état frais. */
    data object WakeUp : VehicleCommand
}

interface VehicleControl {
    /** false tant que l'activation des commandes (SMS + PIN) n'est pas faite. */
    val ready: Flow<Boolean>

    suspend fun send(command: VehicleCommand): Result<Unit>
}

/** Implémentation tant que le canal MQTT n'est pas branché. */
object ControlNotAvailable : VehicleControl {
    override val ready: Flow<Boolean> = flowOf(false)
    override suspend fun send(command: VehicleCommand): Result<Unit> =
        Result.failure(UnsupportedOperationException("Commandes pas encore activées"))
}
