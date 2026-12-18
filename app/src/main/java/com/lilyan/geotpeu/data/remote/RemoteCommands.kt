package com.lilyan.geotpeu.data.remote

import com.lilyan.geotpeu.data.StatusDto
import com.lilyan.geotpeu.domain.CommandError
import com.lilyan.geotpeu.domain.VehicleCommand
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

/** Une requête MQTT prête à publier. */
data class RemoteRequest(val service: String, val parameters: JsonObject)

/**
 * Traduction domaine → protocole MQTT Stellantis (services et paramètres), d'après psa_car_controller
 * (RemoteClient.py) et Home Assistant stellantis_vehicles (coordinator.py). Pur et testable.
 */
object RemoteCommands {

    fun request(command: VehicleCommand, status: StatusDto?): RemoteRequest = when (command) {
        VehicleCommand.StartClimate -> climate("activate", status)
        VehicleCommand.StopClimate -> climate("deactivate", status)
        VehicleCommand.StartCharge -> charge("immediate", delayedTime(status))
        VehicleCommand.StopCharge -> charge("delayed", delayedTime(status))
        is VehicleCommand.ScheduleCharge -> charge("delayed", command.at)
        VehicleCommand.Lock -> RemoteRequest("/Doors", obj("action" to "lock"))
        VehicleCommand.Unlock -> RemoteRequest("/Doors", obj("action" to "unlock"))
        VehicleCommand.Horn -> RemoteRequest("/Horn", obj("nb_horn" to "2", "action" to "activate"))
        VehicleCommand.Lights -> RemoteRequest("/Lights", obj("duration" to "10", "action" to "activate"))
        VehicleCommand.WakeUp -> RemoteRequest("/VehCharge/state", obj("action" to "state"))
    }

    /**
     * La charge immédiate/différée porte toujours l'heure de la charge différée : sans elle on écraserait
     * la programmation de l'utilisateur. Absente du statut → on refuse plutôt que d'inventer une heure.
     */
    private fun delayedTime(status: StatusDto?): LocalTime {
        val raw = (status?.energies.orEmpty() + status?.energy.orEmpty())
            .firstOrNull { it.type == "Electric" }
            ?.let { it.extension?.electric?.charging ?: it.charging }
            ?.nextDelayedTime
        return raw?.let(::timeOfDay) ?: throw CommandError.Missing(
            "Heure de charge programmée inconnue : actualise l'état de la voiture puis réessaie"
        )
    }

    private fun charge(type: String, at: LocalTime) = RemoteRequest(
        "/VehCharge",
        buildJsonObject {
            put("program", buildJsonObject { put("hour", at.hour); put("minute", at.minute) })
            put("type", type)
        },
    )

    private fun climate(action: String, status: StatusDto?) = RemoteRequest(
        "/ThermalPrecond",
        buildJsonObject {
            put("asap", action)
            put("programs", programs(status))
        },
    )

    /** Les 4 créneaux de clim programmée, repris du statut ; créneau vide = heure 34 (marqueur « non réglé »). */
    fun programs(status: StatusDto?): JsonObject {
        val current = (status?.preconditioning ?: status?.preconditionning)?.airConditioning?.programs.orEmpty()
        val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        return buildJsonObject {
            (1..4).forEach { slot ->
                val p = current.firstOrNull { it.slot == slot }
                // Comme la référence : un créneau n'est repris que s'il a une heure ET des jours.
                val at = p?.takeIf { it.occurence?.day?.isNotEmpty() == true }?.start?.let(::timeOfDay)
                put("program$slot", buildJsonObject {
                    put("day", buildJsonArray { days.forEach { d -> add(JsonPrimitive(if (at != null && d in p?.occurence?.day.orEmpty()) 1 else 0)) } })
                    put("hour", at?.hour ?: 34)
                    put("minute", at?.minute ?: 7)
                    put("on", if (at != null && p?.enabled == true) 1 else 0)
                })
            }
        }
    }

    /** « PT22H31M » (durée depuis minuit) → 22:31. */
    fun timeOfDay(iso: String): LocalTime? = runCatching {
        val d = Duration.parse(iso)
        LocalTime.of(d.toHours().toInt() % 24, (d.toMinutes() % 60).toInt()) // toMinutesPart() : API 31+
    }.getOrNull()

    /** Message publié sur psa/RemoteServices/from/cid/<client><service>. */
    fun message(request: RemoteRequest, accessToken: String, customerId: String, vin: String, now: Instant, correlationId: String) =
        buildJsonObject {
            put("access_token", accessToken)
            put("customer_id", customerId)
            put("correlation_id", correlationId)
            put("req_date", DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC).format(now))
            put("vin", vin)
            put("req_parameters", request.parameters)
        }

    /** UUID sans tirets + date UTC à la milliseconde, comme l'appli officielle. */
    fun correlationId(now: Instant, uuid: UUID = UUID.randomUUID()): String =
        uuid.toString().replace("-", "") +
            DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS").withZone(ZoneOffset.UTC).format(now)

    fun requestTopic(customerId: String, service: String) = "psa/RemoteServices/from/cid/$customerId$service"
    fun responseTopic(customerId: String) = "psa/RemoteServices/to/cid/$customerId/#"
    fun eventTopic(vin: String) = "psa/RemoteServices/events/MPHRTServices/$vin"

    private fun obj(vararg pairs: Pair<String, String>): JsonObject =
        JsonObject(pairs.associate { (k, v) -> k to JsonPrimitive(v) as JsonElement })
}

/** Ce que la voiture répond à une commande. */
sealed interface RemoteReply {
    data object Done : RemoteReply
    /** 900/903 en cours, 901 voiture en réveil. */
    data class InProgress(val wakingUp: Boolean) : RemoteReply
    /** 400 : token MQTT refusé, à rafraîchir puis renvoyer une fois. */
    data object TokenRejected : RemoteReply
    data class Failed(val reason: String) : RemoteReply
}

/**
 * Lecture d'une réponse MQTT (return_code ou process_code), avec les raisons d'échec connues
 * (énumérations de l'appli officielle, relevées par Home Assistant).
 */
object RemoteReplies {
    fun parse(service: String, data: JsonObject): RemoteReply? {
        val code = (data["return_code"] ?: data["process_code"])?.let { (it as? JsonPrimitive)?.content } ?: return null
        val reason = (data["reason"] as? JsonPrimitive)?.content
        return when (code) {
            "0", "1" -> RemoteReply.Done
            "900", "903" -> RemoteReply.InProgress(wakingUp = false)
            "901" -> RemoteReply.InProgress(wakingUp = true)
            "400" -> if (reason == "[authorization.denied.cvs.response.no.matching.service.key]") {
                RemoteReply.Failed("Cette commande n'est pas disponible pour ta voiture")
            } else RemoteReply.TokenRejected
            else -> RemoteReply.Failed(failure(service, data["resp_data"] as? JsonObject, code))
        }
    }

    private fun failure(service: String, resp: JsonObject?, code: String): String {
        val error = resp?.get("error")?.int()
        val lock = resp?.get("lock_resp_state")?.int()
        val specific = when {
            service == "/Doors" && lock != null -> when (lock) {
                2 -> "Refusé : une porte est ouverte"
                3 -> "Refusé par la voiture"
                5 -> "Refusé : la clé est dans la voiture"
                else -> null
            }
            service.startsWith("/VehCharge") && error != null -> when (error) {
                0 -> "Refusé : la voiture est en veille"
                1 -> "Déjà en cours"
                2 -> "Problème de communication avec la voiture"
                3 -> "Refusé : la voiture est en marche"
                else -> null
            }
            service == "/ThermalPrecond" && error != null -> when (error) {
                0, 3 -> "Refusé : la voiture est en marche"
                1 -> "La climatisation est déjà en marche"
                2 -> "Problème de communication avec la voiture"
                4 -> "La climatisation n'est pas en marche"
                else -> null
            }
            (service == "/Horn" || service == "/Lights") && error != null -> when (error) {
                0 -> "Refusé : la voiture est en marche"
                1, 2 -> "Attends un peu avant de recommencer"
                else -> null
            }
            else -> null
        }
        return specific ?: when (code) {
            "300" -> "La voiture n'a pas répondu à temps"
            "113" -> "Voiture inconnue de Stellantis pour ce compte"
            else -> "Commande refusée (code $code)"
        }
    }

    private fun JsonElement.int(): Int? = (this as? JsonPrimitive)?.content?.toIntOrNull()
}
