package com.lilyan.geotpeu.data

import com.lilyan.geotpeu.domain.ChargingStatus
import com.lilyan.geotpeu.domain.VehicleCommand
import com.lilyan.geotpeu.domain.VehicleControl
import com.lilyan.geotpeu.domain.VehicleSnapshot

/**
 * Limite de charge gérée par l'appli (comme Home Assistant) : la voiture n'en a pas via l'API.
 * Quand un relevé montre la charge en cours au-delà du seuil, on envoie l'arrêt, une fois par relevé.
 * ponytail: vérifié au rythme des refresh (≈15 min) : la charge peut dépasser de quelques %.
 */
class ChargeLimiter(private val store: SessionStore, private val control: () -> VehicleControl) {

    suspend fun onNewSnapshot(current: VehicleSnapshot) {
        val session = store.current()
        val limit = session.chargeLimit ?: return
        val charge = current.charge
        if (charge.status !is ChargingStatus.Charging || charge.soc.value < limit) return
        val readAt = charge.readAt.epochSecond
        if (session.chargeLimitHandledAt == readAt) return
        store.update { it.copy(chargeLimitHandledAt = readAt) }
        control().send(VehicleCommand.StopCharge)
    }
}
