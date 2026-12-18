package com.lilyan.geotpeu.data

import com.lilyan.geotpeu.domain.BatteryHealth
import com.lilyan.geotpeu.domain.ChargeSpeed
import com.lilyan.geotpeu.domain.ChargingStatus
import com.lilyan.geotpeu.domain.ClimateState
import com.lilyan.geotpeu.domain.GeoPoint
import com.lilyan.geotpeu.domain.LockState
import com.lilyan.geotpeu.domain.Opening
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant

class ChargeStateMapperTest {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }
    private val now = Instant.parse("2026-12-17T22:00:00Z")

    private fun load(name: String) = json.decodeFromString<StatusDto>(
        javaClass.classLoader!!.getResource(name)!!.readText()
    ).toSnapshot(now)

    @Test
    fun `format actuel - energies et extension electric`() {
        val s = load("status_current.json")
        assertEquals(64, s.charge.soc.value)
        assertEquals(231, s.charge.autonomy.km)
        assertEquals(
            ChargingStatus.Charging(Duration.ofMinutes(85), 42, ChargeSpeed.Slow),
            s.charge.status,
        )
        assertEquals(Instant.parse("2026-12-17T21:38:12Z"), s.charge.readAt)
        assertEquals(Instant.parse("2026-12-17T23:03:12Z"), s.charge.estimatedEnd())
        assertEquals(BatteryHealth(94.5, BatteryHealth.Basis.Capacity), s.batteryHealth)
        assertEquals(ClimateState.On, s.climate)
        assertEquals(LockState.Unlocked, s.lock)
        assertEquals(listOf(Opening("Conducteur", false), Opening("Coffre", true)), s.openings)
        assertEquals(91, s.aux12VLevel?.value)
        assertEquals(7.5, s.outsideTempC)
        assertEquals(false, s.moving)
        assertEquals(23456, s.odometerKm)
        assertEquals(GeoPoint(lat = 48.8566, lon = 2.3522), s.position)
    }

    @Test
    fun `ancien format - energy et preconditionning`() {
        val s = load("status_legacy.json")
        assertEquals(59, s.charge.soc.value)
        assertEquals(122, s.charge.autonomy.km)
        assertEquals(ChargingStatus.Disconnected, s.charge.status)
        assertEquals(Instant.parse("2022-03-26T11:02:54Z"), s.charge.readAt)
        assertEquals(ClimateState.Off, s.climate)
        assertEquals(LockState.Unknown, s.lock)
        assertEquals(83, s.aux12VLevel?.value)
        assertEquals(true, s.moving)
        assertEquals(3196, s.odometerKm)
        assertNull(s.batteryHealth)
    }

    @Test
    fun `statut minimal - aucun crash, champs absents a null`() {
        val s = json.decodeFromString<StatusDto>("""{"energies":[{"type":"Electric"}]}""").toSnapshot(now)
        assertEquals(0, s.charge.soc.value)
        assertEquals(now, s.charge.readAt)
        assertEquals(ClimateState.Unknown, s.climate)
        assertNull(s.position)
    }

    @Test
    fun `sans capacite, la resistance sert de sante batterie (cas e-208 2026)`() {
        val s = json.decodeFromString<StatusDto>(
            """{"energies":[{"type":"Electric","extension":{"electric":{"battery":{"health":{"resistance":100}}}}}]}"""
        ).toSnapshot(now)
        assertEquals(BatteryHealth(100.0, BatteryHealth.Basis.Resistance), s.batteryHealth)
    }

    @Test
    fun `branchee mais inactive`() {
        val s = json.decodeFromString<StatusDto>(
            """{"energies":[{"type":"Electric","extension":{"electric":{"charging":{"plugged":true,"status":"Stopped"}}}}]}"""
        ).toSnapshot(now)
        assertEquals(ChargingStatus.Plugged, s.charge.status)
    }
}
