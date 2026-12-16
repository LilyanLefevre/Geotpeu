package com.lilyan.geotpeu.domain

import java.time.Duration
import java.time.Instant

@JvmInline
value class Percent private constructor(val value: Int) {
    companion object {
        fun of(raw: Number): Percent = Percent(raw.toDouble().toInt().coerceIn(0, 100))
    }
}

@JvmInline
value class Distance(val km: Int)

enum class ChargeSpeed { Slow, Quick, Unknown }

sealed interface ChargingStatus {
    data object Disconnected : ChargingStatus
    /** Branchée mais ne charge pas (en pause, programmée, stoppée). */
    data object Plugged : ChargingStatus
    data class Charging(
        val remaining: Duration?,
        val rateKmPerHour: Int?,
        val speed: ChargeSpeed,
    ) : ChargingStatus
    data object Finished : ChargingStatus
    data object Failure : ChargingStatus
}

data class ChargeState(
    val soc: Percent,
    val autonomy: Distance,
    val status: ChargingStatus,
    /** Moment où la voiture a remonté cette donnée (pas celui de l'appel API). */
    val readAt: Instant,
) {
    fun age(now: Instant = Instant.now()): Duration = Duration.between(readAt, now)

    /** Heure estimée de fin de charge, si la voiture la donne. */
    fun estimatedEnd(): Instant? =
        (status as? ChargingStatus.Charging)?.remaining?.let { readAt.plus(it) }
}
