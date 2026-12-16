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
    val aux12V: Double?,
    val moving: Boolean?,
    val position: GeoPoint?,
    /** Moment où on a reçu cette donnée de l'API. */
    val fetchedAt: Instant,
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
