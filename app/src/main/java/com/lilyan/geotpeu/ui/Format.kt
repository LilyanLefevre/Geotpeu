package com.lilyan.geotpeu.ui

import com.lilyan.geotpeu.domain.ChargeSpeed
import com.lilyan.geotpeu.domain.ChargeState
import com.lilyan.geotpeu.domain.ChargingStatus
import com.lilyan.geotpeu.domain.ClimateFailure
import com.lilyan.geotpeu.domain.ClimateState
import com.lilyan.geotpeu.domain.LockState
import com.lilyan.geotpeu.domain.RefreshError
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Libellés partagés entre l'appli et le widget. */
object Format {
    private val hour = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())
    private val km = NumberFormat.getIntegerInstance(Locale.FRANCE)

    fun km(value: Int) = "${km.format(value)} km"

    fun status(state: ChargeState, short: Boolean = false): String = when (val s = state.status) {
        is ChargingStatus.Charging -> {
            val end = state.estimatedEnd()
            when {
                end == null -> "En charge"
                short -> "Charge → ${hour.format(end)}"
                else -> "En charge · fin vers ${hour.format(end)}"
            }
        }
        ChargingStatus.Plugged -> "Branchée"
        ChargingStatus.Finished -> "Charge terminée"
        ChargingStatus.Failure -> "Erreur de charge"
        ChargingStatus.Disconnected -> "Débranchée"
    }

    fun speed(status: ChargingStatus): String? = (status as? ChargingStatus.Charging)?.let { c ->
        listOfNotNull(
            when (c.speed) {
                ChargeSpeed.Slow -> "Charge lente"
                ChargeSpeed.Quick -> "Charge rapide"
                ChargeSpeed.Unknown -> null
            },
            c.rateKmPerHour?.let { "+$it km/h" },
        ).joinToString(" · ").ifEmpty { null }
    }

    fun remaining(status: ChargingStatus): String? =
        (status as? ChargingStatus.Charging)?.remaining?.let(::duration)

    fun duration(d: Duration): String {
        val h = d.toHours()
        val m = d.minusHours(h).toMinutes()
        return if (h > 0) "${h} h ${"%02d".format(m)}" else "$m min"
    }

    fun age(at: Instant, now: Instant = Instant.now()): String {
        val age = Duration.between(at, now)
        return when {
            age.toMinutes() < 1 -> "à l'instant"
            age.toHours() < 1 -> "il y a ${age.toMinutes()} min"
            age.toDays() < 1 -> "il y a ${age.toHours()} h"
            else -> "il y a ${age.toDays()} j"
        }
    }

    fun climate(c: ClimateState): String = when (c) {
        ClimateState.On -> "En marche"
        ClimateState.Off -> "Arrêté"
        ClimateState.Unknown -> "—"
        is ClimateState.Failure -> when (c.cause) {
            ClimateFailure.DoorOpened -> "Échec : porte ouverte"
            ClimateFailure.LowBattery -> "Échec : batterie faible"
            ClimateFailure.WindowsOpen -> "Échec : vitre ouverte"
            ClimateFailure.Defect -> "Échec : défaut"
            ClimateFailure.Other -> "Échec"
        }
    }

    fun lock(l: LockState): String = when (l) {
        LockState.Locked -> "Verrouillée"
        LockState.Unlocked -> "Déverrouillée"
        LockState.Unknown -> "—"
    }

    fun error(e: Throwable): String = when (e) {
        is RefreshError.Offline -> "Pas de connexion. Les données affichées sont celles en cache."
        is RefreshError.Timeout -> "Stellantis ne répond pas. Réessaie dans un instant."
        is RefreshError.NotAuthenticated -> "Session expirée. Reconnecte-toi."
        is RefreshError.RateLimited ->
            "Stellantis limite ton compte (trop d'appels). Pause jusqu'à ${
                java.time.format.DateTimeFormatter.ofPattern("HH:mm").withZone(java.time.ZoneId.systemDefault()).format(e.until)
            }."
        is RefreshError.Server -> "Les serveurs Stellantis ont répondu ${e.code}."
        else -> "Erreur : ${e.message ?: "inconnue"}"
    }
}
