package com.lilyan.geotpeu.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant

class ChargeAlertTest {
    private val t0 = Instant.parse("2026-12-18T20:00:00Z")
    private val charging = ChargingStatus.Charging(Duration.ofMinutes(60), 40, ChargeSpeed.Slow)

    private fun snap(soc: Int, status: ChargingStatus, minutes: Long) = VehicleSnapshot(
        charge = ChargeState(Percent.of(soc), Distance(soc * 3), status, t0.plusSeconds(minutes * 60)),
        batteryHealth = null, climate = ClimateState.Unknown, lock = LockState.Unknown, openings = emptyList(),
        odometerKm = null, outsideTempC = null, aux12VLevel = null, moving = false, position = null,
        fetchedAt = t0.plusSeconds(minutes * 60),
    )

    @Test
    fun `seuil franchi pendant la charge - une alerte`() {
        assertEquals(listOf(ChargeAlert.ThresholdReached(80)), chargeAlerts(snap(76, charging, 0), snap(82, charging, 15), 80))
    }

    @Test
    fun `deja au-dessus du seuil - pas de nouvelle alerte`() {
        assertEquals(emptyList<ChargeAlert>(), chargeAlerts(snap(82, charging, 0), snap(85, charging, 15), 80))
    }

    @Test
    fun `fin de charge - alerte, une seule fois`() {
        val finished = snap(100, ChargingStatus.Finished, 30)
        assertEquals(listOf(ChargeAlert.Finished), chargeAlerts(snap(97, charging, 15), finished, 80))
        assertEquals(emptyList<ChargeAlert>(), chargeAlerts(finished, snap(100, ChargingStatus.Finished, 45), 80))
    }

    @Test
    fun `meme releve de la voiture ou premier refresh - rien`() {
        assertEquals(emptyList<ChargeAlert>(), chargeAlerts(snap(76, charging, 0), snap(82, charging, 0), 80))
        assertEquals(emptyList<ChargeAlert>(), chargeAlerts(null, snap(82, charging, 15), 80))
    }

    @Test
    fun `seuil atteint en roulant ou debranchee - pas d'alerte de charge`() {
        assertEquals(emptyList<ChargeAlert>(), chargeAlerts(snap(76, ChargingStatus.Disconnected, 0), snap(82, ChargingStatus.Disconnected, 15), 80))
    }
}
