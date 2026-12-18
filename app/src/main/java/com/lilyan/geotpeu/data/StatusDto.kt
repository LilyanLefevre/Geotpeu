package com.lilyan.geotpeu.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * DTO de l'API Connected Car v4 : seulement les champs utiles, le reste est ignoré.
 *
 * L'API a deux formats selon les véhicules et les époques, on accepte les deux :
 * - actuel : energies[].extension.electric.{charging, battery}, doorsState.lockedStates ;
 * - ancien : energy[].{charging, battery}, doorsState.lockedState.
 * La section clim s'écrit « preconditioning » ou « preconditionning » (sic).
 * Sources : psa_car_controller (tests/data/car_status.py) et l'intégration
 * Home Assistant stellantis_vehicles (const.py, coordinator.py).
 */

@Serializable
data class VehiclesDto(@SerialName("_embedded") val embedded: Embedded? = null) {
    @Serializable
    data class Embedded(val vehicles: List<VehicleDto> = emptyList())
}

@Serializable
data class VehicleDto(
    val id: String,
    val vin: String? = null,
    val label: String? = null,
    val brand: String? = null,
    /** Rendus officiels du véhicule exact (modèle, couleur), le premier sert de photo. */
    val pictures: List<String> = emptyList(),
)

@Serializable
data class StatusDto(
    val updatedAt: String? = null,
    val energies: List<EnergyDto> = emptyList(),
    val energy: List<EnergyDto> = emptyList(),
    val preconditioning: PreconditioningDto? = null,
    @SerialName("preconditionning") val preconditionning: PreconditioningDto? = null,
    val doorsState: DoorsStateDto? = null,
    val odometer: OdometerDto? = null,
    val environment: EnvironmentDto? = null,
    /** Batterie de servitude 12 V. Malgré son nom, `voltage` est un niveau en %. */
    val battery: AuxBatteryDto? = null,
    val kinetic: KineticDto? = null,
    val lastPosition: PositionDto? = null,
)

@Serializable
data class EnergyDto(
    val type: String? = null,
    val level: Double? = null,
    val autonomy: Double? = null,
    val updatedAt: String? = null,
    val createdAt: String? = null,
    val extension: EnergyExtensionDto? = null,
    // Ancien format : directement sous l'énergie.
    val charging: ChargingDto? = null,
    val battery: TractionBatteryDto? = null,
)

@Serializable
data class EnergyExtensionDto(val electric: ElectricExtensionDto? = null)

@Serializable
data class ElectricExtensionDto(val charging: ChargingDto? = null, val battery: TractionBatteryDto? = null)

@Serializable
data class ChargingDto(
    val plugged: Boolean? = null,
    /** InProgress, Stopped, Finished, Failure, Disconnected (aussi renvoyé branchée mais inactive). */
    val status: String? = null,
    /** Durée ISO-8601, ex. PT1H30M. */
    val remainingTime: String? = null,
    val chargingRate: Int? = null,
    val chargingMode: String? = null,
    /** Heure de la charge différée, en durée depuis minuit (ex. PT22H31M). */
    val nextDelayedTime: String? = null,
)

@Serializable
data class TractionBatteryDto(val health: BatteryHealthDto? = null)

@Serializable
data class BatteryHealthDto(val capacity: Double? = null, val resistance: Double? = null)

@Serializable
data class PreconditioningDto(val airConditioning: AirConditioningDto? = null)

@Serializable
data class AirConditioningDto(
    val status: String? = null,
    val failureCause: String? = null,
    val programs: List<PreconditioningProgramDto> = emptyList(),
)

/** Programme de clim : on les renvoie tels quels à chaque commande clim, sinon ils seraient effacés. */
@Serializable
data class PreconditioningProgramDto(
    val enabled: Boolean? = null,
    val slot: Int? = null,
    val start: String? = null,
    val occurence: OccurenceDto? = null,
)

@Serializable
data class OccurenceDto(val day: List<String> = emptyList())

@Serializable
data class DoorsStateDto(
    val lockedStates: List<String> = emptyList(),
    val lockedState: List<String> = emptyList(),
    val opening: List<DoorOpeningDto> = emptyList(),
)

@Serializable
data class DoorOpeningDto(val identifier: String? = null, val state: String? = null)

@Serializable
data class OdometerDto(val mileage: Double? = null)

@Serializable
data class EnvironmentDto(val air: AirDto? = null)

@Serializable
data class AirDto(val temp: Double? = null)

@Serializable
data class AuxBatteryDto(val voltage: Double? = null)

@Serializable
data class KineticDto(val moving: Boolean? = null)

@Serializable
data class PositionDto(val geometry: GeometryDto? = null)

/** GeoJSON : [longitude, latitude, altitude]. */
@Serializable
data class GeometryDto(val coordinates: List<Double> = emptyList())
