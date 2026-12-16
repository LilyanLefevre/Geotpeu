package com.lilyan.geotpeu.data

import com.lilyan.geotpeu.domain.ChargeSpeed
import com.lilyan.geotpeu.domain.ChargeState
import com.lilyan.geotpeu.domain.ChargingStatus
import com.lilyan.geotpeu.domain.Distance
import com.lilyan.geotpeu.domain.Percent
import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.Instant

internal fun StatusDto.toChargeState(now: Instant = Instant.now()): ChargeState {
    val electric = energy.firstOrNull { it.type == "Electric" }
        ?: throw IllegalStateException("Pas de bloc énergie électrique dans le statut")
    return ChargeState(
        soc = Percent.of(electric.level ?: 0.0),
        autonomy = Distance(electric.autonomy?.toInt() ?: 0),
        status = electric.charging.toStatus(),
        readAt = electric.updatedAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: now,
    )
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

// --- Cache local (format stable, indépendant du DTO de l'API) ---

@Serializable
data class CachedChargeState(
    val soc: Int,
    val autonomyKm: Int,
    val status: String,
    val remainingSec: Long? = null,
    val rateKmh: Int? = null,
    val speed: String? = null,
    val readAtEpochSec: Long,
)

internal fun ChargeState.toCached(): CachedChargeState {
    val charging = status as? ChargingStatus.Charging
    return CachedChargeState(
        soc = soc.value,
        autonomyKm = autonomy.km,
        status = when (status) {
            ChargingStatus.Disconnected -> "disconnected"
            ChargingStatus.Plugged -> "plugged"
            is ChargingStatus.Charging -> "charging"
            ChargingStatus.Finished -> "finished"
            ChargingStatus.Failure -> "failure"
        },
        remainingSec = charging?.remaining?.seconds,
        rateKmh = charging?.rateKmPerHour,
        speed = charging?.speed?.name,
        readAtEpochSec = readAt.epochSecond,
    )
}

internal fun CachedChargeState.toDomain(): ChargeState = ChargeState(
    soc = Percent.of(soc),
    autonomy = Distance(autonomyKm),
    status = when (status) {
        "plugged" -> ChargingStatus.Plugged
        "charging" -> ChargingStatus.Charging(
            remaining = remainingSec?.let(Duration::ofSeconds),
            rateKmPerHour = rateKmh,
            speed = speed?.let { runCatching { ChargeSpeed.valueOf(it) }.getOrNull() } ?: ChargeSpeed.Unknown,
        )
        "finished" -> ChargingStatus.Finished
        "failure" -> ChargingStatus.Failure
        else -> ChargingStatus.Disconnected
    },
    readAt = Instant.ofEpochSecond(readAtEpochSec),
)
