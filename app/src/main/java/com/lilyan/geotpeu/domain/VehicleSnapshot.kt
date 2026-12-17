package com.lilyan.geotpeu.domain

import java.time.Instant

/** Tout ce qu'on sait de la voiture, à un instant donné. Les champs absents de l'API sont null. */
data class VehicleSnapshot(
    val charge: ChargeState,
    /** State of Health de la batterie de traction, en %. Pas toujours fourni par l'API. */
    val sohPercent: Double?,
    val climate: ClimateState,
    val lock: LockState,
    val openings: List<Opening>,
    val odometerKm: Int?,
    val outsideTempC: Double?,
    /** Charge de la batterie 12 V (l'API la nomme « voltage » mais c'est un %). */
    val aux12VLevel: Percent?,
    val moving: Boolean?,
    val position: GeoPoint?,
    /** Moment où on a reçu cette donnée de l'API. */
    val fetchedAt: Instant,
)

/** Identité du véhicule, stable entre deux refresh. */
data class VehicleInfo(
    val name: String,
    val brand: String,
    /** Photo officielle déjà détourée, en cache local. Null tant qu'elle n'est pas téléchargée. */
    val picturePath: String?,
)

data class GeoPoint(val lat: Double, val lon: Double)

data class Opening(val name: String, val open: Boolean)

sealed interface ClimateState {
    data object Off : ClimateState
    data object On : ClimateState
    data class Failure(val cause: ClimateFailure) : ClimateState
    data object Unknown : ClimateState
}

enum class ClimateFailure { DoorOpened, LowBattery, WindowsOpen, Defect, Other }

enum class LockState { Locked, Unlocked, Unknown }
