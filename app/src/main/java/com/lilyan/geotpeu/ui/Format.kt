package com.lilyan.geotpeu.ui

import com.lilyan.geotpeu.domain.ChargeSpeed
import com.lilyan.geotpeu.domain.ChargeState
import com.lilyan.geotpeu.domain.ChargingStatus
import com.lilyan.geotpeu.domain.ClimateFailure
import com.lilyan.geotpeu.domain.ClimateState
import com.lilyan.geotpeu.domain.LockState
import com.lilyan.geotpeu.domain.RefreshError
import com.lilyan.geotpeu.domain.VehicleCommand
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

    fun clock(at: Instant): String = hour.format(at)

    /** « 21:38 », « hier 21:38 » ou « 12/12 21:38 » : ne vieillit pas sur un écran figé (widget). */
    fun stamp(at: Instant, now: Instant = Instant.now()): String {
        val zone = ZoneId.systemDefault()
        val day = at.atZone(zone).toLocalDate()
        val today = now.atZone(zone).toLocalDate()
        return when (day) {
            today -> hour.format(at)
            today.minusDays(1) -> "hier ${hour.format(at)}"
            else -> "${DateTimeFormatter.ofPattern("dd/MM").format(day)} ${hour.format(at)}"
        }
    }

    /** « 100 % » ou « 94,5 % ». */
    fun percent(value: Double): String =
        if (value % 1.0 == 0.0) "${value.toInt()} %" else String.format(Locale.FRANCE, "%.1f %%", value)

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

    /** Ligne d'état complète : « En charge lente · fin vers 23:03 · +42 km/h ». */
    fun statusLine(state: ChargeState): String {
        val c = state.status as? ChargingStatus.Charging ?: return status(state)
        val head = when (c.speed) {
            ChargeSpeed.Slow -> "En charge lente"
            ChargeSpeed.Quick -> "En charge rapide"
            ChargeSpeed.Unknown -> "En charge"
        }
        return listOfNotNull(
            head,
            state.estimatedEnd()?.let { "fin vers ${hour.format(it)}" },
            c.rateKmPerHour?.let { "+$it km/h" },
        ).joinToString(" · ")
    }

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
        ClimateState.Off -> "Arrêtée"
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

    /** Nom court d'une commande du widget (clé de l'action). */
    fun commandName(key: String): String = when (key) {
        "StartClimate", "StopClimate" -> "Clim"
        "StartCharge", "StopCharge" -> "Charge"
        "Lock" -> "Verrouillage"
        else -> key
    }

    fun commandDone(c: VehicleCommand): String = when (c) {
        VehicleCommand.StartClimate -> "Climatisation démarrée"
        VehicleCommand.StopClimate -> "Climatisation arrêtée"
        VehicleCommand.StartCharge -> "Charge démarrée"
        VehicleCommand.StopCharge -> "Charge arrêtée"
        is VehicleCommand.ScheduleCharge -> "Charge programmée à ${"%02d:%02d".format(c.at.hour, c.at.minute)}"
        VehicleCommand.Lock -> "Voiture verrouillée"
        VehicleCommand.Unlock -> "Voiture déverrouillée"
        VehicleCommand.Horn -> "Klaxon envoyé"
        VehicleCommand.Lights -> "Appel de phares envoyé"
        VehicleCommand.WakeUp -> "Voiture réveillée : nouvel état dans un instant"
    }

    fun error(e: Throwable): String = when (e) {
        is RefreshError.Offline -> "Pas de connexion. Les données affichées sont celles en cache."
        is RefreshError.Timeout -> "Stellantis ne répond pas. Réessaie dans un instant."
        is RefreshError.NotAuthenticated -> "Session expirée. Reconnecte-toi."
        is RefreshError.RateLimited ->
            "Stellantis limite ton compte (trop d'appels). Pause jusqu'à ${hour.format(e.until)}."
        is RefreshError.Server -> "Les serveurs Stellantis ont répondu ${e.code}."
        else -> "Erreur : ${e.message ?: "inconnue"}"
    }
}
