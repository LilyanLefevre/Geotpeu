package com.lilyan.geotpeu.data

import com.lilyan.geotpeu.domain.BatteryHealth
import com.lilyan.geotpeu.domain.ChargeSpeed
import com.lilyan.geotpeu.domain.ChargeState
import com.lilyan.geotpeu.domain.ChargingStatus
import com.lilyan.geotpeu.domain.ClimateFailure
import com.lilyan.geotpeu.domain.ClimateState
import com.lilyan.geotpeu.domain.Distance
import com.lilyan.geotpeu.domain.GeoPoint
import com.lilyan.geotpeu.domain.LockState
import com.lilyan.geotpeu.domain.Opening
import com.lilyan.geotpeu.domain.Percent
import com.lilyan.geotpeu.domain.VehicleSnapshot
import java.time.Duration
import java.time.Instant

/** Mapping pur DTO → domaine. Tolérant : un champ absent donne null, jamais un crash. */
internal fun StatusDto.toSnapshot(fetchedAt: Instant): VehicleSnapshot {
    val electric = (energies + energy).firstOrNull { it.type == "Electric" }
        ?: throw IllegalStateException("Pas de bloc énergie électrique dans le statut")
    val ext = electric.extension?.electric
    return VehicleSnapshot(
        charge = ChargeState(
            soc = Percent.of(electric.level ?: 0.0),
            autonomy = Distance(electric.autonomy?.toInt() ?: 0),
            status = (ext?.charging ?: electric.charging).toStatus(),
            readAt = listOf(electric.updatedAt, electric.createdAt, updatedAt)
                .firstNotNullOfOrNull { it?.let { t -> runCatching { Instant.parse(t) }.getOrNull() } } ?: fetchedAt,
        ),
        batteryHealth = (ext?.battery ?: electric.battery)?.health.toBatteryHealth(),
        climate = (preconditioning ?: preconditionning)?.airConditioning.toClimate(),
        lock = doorsState.toLock(),
        openings = doorsState?.opening.orEmpty().mapNotNull { o ->
            val id = o.identifier ?: return@mapNotNull null
            Opening(doorName(id), o.state == "Open")
        },
        odometerKm = odometer?.mileage?.toInt(),
        outsideTempC = environment?.air?.temp,
        aux12VLevel = battery?.voltage?.takeIf { it > 0 }?.let(Percent::of),
        moving = kinetic?.moving,
        position = lastPosition?.geometry?.coordinates
            ?.takeIf { it.size >= 2 }
            ?.let { GeoPoint(lat = it[1], lon = it[0]) },
        fetchedAt = fetchedAt,
    )
}

/** Capacité si la voiture la donne, sinon résistance. Hors de 1..100 % (valeurs aberrantes vues > 100), ignoré. */
private fun BatteryHealthDto?.toBatteryHealth(): BatteryHealth? {
    val valid = 1.0..100.0
    this?.capacity?.takeIf { it in valid }?.let { return BatteryHealth(it, BatteryHealth.Basis.Capacity) }
    this?.resistance?.takeIf { it in valid }?.let { return BatteryHealth(it, BatteryHealth.Basis.Resistance) }
    return null
}

private fun ChargingDto?.toStatus(): ChargingStatus = when (this?.status) {
    "InProgress" -> ChargingStatus.Charging(
        remaining = remainingTime?.let { runCatching { Duration.parse(it) }.getOrNull() },
        rateKmPerHour = chargingRate?.takeIf { it > 0 },
        speed = when (chargingMode) {
            "Slow" -> ChargeSpeed.Slow
            "Quick" -> ChargeSpeed.Quick
            else -> ChargeSpeed.Unknown
        },
    )
    "Finished" -> ChargingStatus.Finished
    "Failure" -> ChargingStatus.Failure
    else -> if (this?.plugged == true) ChargingStatus.Plugged else ChargingStatus.Disconnected
}

private fun AirConditioningDto?.toClimate(): ClimateState = when (this?.status) {
    "Enabled" -> ClimateState.On
    "Disabled", "Finished" -> ClimateState.Off
    "Failure" -> ClimateState.Failure(
        when (failureCause) {
            "DoorOpened" -> ClimateFailure.DoorOpened
            "LowBattery" -> ClimateFailure.LowBattery
            "WindowsRoofOpened" -> ClimateFailure.WindowsOpen
            "Defect" -> ClimateFailure.Defect
            else -> ClimateFailure.Other
        }
    )
    else -> ClimateState.Unknown
}

private fun DoorsStateDto?.toLock(): LockState {
    val states = this?.lockedStates.orEmpty().ifEmpty { this?.lockedState.orEmpty() }
    return when {
        states.isEmpty() -> LockState.Unknown
        states.any { it.contains("Unlocked") } -> LockState.Unlocked
        states.any { it == "Locked" || it == "SuperLocked" } -> LockState.Locked
        else -> LockState.Unknown
    }
}

private fun doorName(id: String) = when (id) {
    "Driver" -> "Conducteur"
    "Passenger" -> "Passager"
    "RearLeft" -> "Arrière gauche"
    "RearRight" -> "Arrière droite"
    "Trunk" -> "Coffre"
    "RearWindow" -> "Lunette"
    "RoofWindow" -> "Toit"
    else -> id
}
