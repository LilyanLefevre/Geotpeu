package com.lilyan.geotpeu.data.remote

import com.lilyan.geotpeu.data.StatusDto
import com.lilyan.geotpeu.domain.CommandError
import com.lilyan.geotpeu.domain.VehicleCommand
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant
import java.time.LocalTime
import java.util.UUID

/** Formats de messages comparés à psa_car_controller (RemoteClient.py, mqtt_request.py) et HA (coordinator.py). */
class RemoteCommandsTest {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }

    /** Statut réel (forme) : charge différée à 22:31, un programme de clim lun-ven 07:15 actif en créneau 2. */
    private val status = json.decodeFromString<StatusDto>(
        """{"energies":[{"type":"Electric","extension":{"electric":{"charging":{"nextDelayedTime":"PT22H31M"}}}}],
           "preconditioning":{"airConditioning":{"status":"Disabled","programs":[
             {"enabled":true,"slot":2,"recurrence":"Daily","start":"PT7H15M","occurence":{"day":["Mon","Tue","Wed","Thu","Fri"]}},
             {"enabled":false,"slot":3,"start":"PT8H"}]}}}"""
    )

    private fun params(c: VehicleCommand) = RemoteCommands.request(c, status)

    @Test
    fun `services et parametres de chaque commande`() {
        assertEquals("/Doors" to """{"action":"lock"}""", params(VehicleCommand.Lock).flat())
        assertEquals("/Doors" to """{"action":"unlock"}""", params(VehicleCommand.Unlock).flat())
        assertEquals("/Horn" to """{"nb_horn":"2","action":"activate"}""", params(VehicleCommand.Horn).flat())
        assertEquals("/Lights" to """{"duration":"10","action":"activate"}""", params(VehicleCommand.Lights).flat())
        assertEquals("/VehCharge/state" to """{"action":"state"}""", params(VehicleCommand.WakeUp).flat())
        assertEquals("/VehCharge" to """{"program":{"hour":22,"minute":31},"type":"immediate"}""", params(VehicleCommand.StartCharge).flat())
        assertEquals("/VehCharge" to """{"program":{"hour":22,"minute":31},"type":"delayed"}""", params(VehicleCommand.StopCharge).flat())
        assertEquals(
            "/VehCharge" to """{"program":{"hour":6,"minute":45},"type":"delayed"}""",
            params(VehicleCommand.ScheduleCharge(LocalTime.of(6, 45))).flat(),
        )
    }

    @Test
    fun `la clim renvoie les programmes existants (sinon ils seraient effaces)`() {
        val p = params(VehicleCommand.StartClimate)
        assertEquals("/ThermalPrecond", p.service)
        assertEquals("activate", p.parameters["asap"].toString().trim('"'))
        val programs = p.parameters["programs"]!!.jsonObject
        assertEquals("""{"day":[1,1,1,1,1,0,0],"hour":7,"minute":15,"on":1}""", programs["program2"].toString())
        // Créneau sans jours : laissé vide, comme la référence. Créneaux absents : marqueur 34:07.
        assertEquals("""{"day":[0,0,0,0,0,0,0],"hour":34,"minute":7,"on":0}""", programs["program3"].toString())
        assertEquals("""{"day":[0,0,0,0,0,0,0],"hour":34,"minute":7,"on":0}""", programs["program1"].toString())
        assertEquals("deactivate", params(VehicleCommand.StopClimate).parameters["asap"].toString().trim('"'))
    }

    @Test
    fun `sans heure de charge differee, on refuse au lieu d'ecraser la programmation`() {
        assertThrows(CommandError.Missing::class.java) { RemoteCommands.request(VehicleCommand.StartCharge, StatusDto()) }
    }

    @Test
    fun `message, sujet et identifiant de correlation`() {
        val now = Instant.parse("2026-12-18T14:05:09.123Z")
        val id = RemoteCommands.correlationId(now, UUID.fromString("12345678-1234-1234-1234-1234567890ab"))
        assertEquals("123456781234123412341234567890ab" + "20261218140509123", id)
        val m = RemoteCommands.message(params(VehicleCommand.Lock), "tok", "AP-cust", "VIN123", now, id)
        assertEquals(
            """{"access_token":"tok","customer_id":"AP-cust","correlation_id":"$id","req_date":"2026-12-18T14:05:09Z","vin":"VIN123","req_parameters":{"action":"lock"}}""",
            m.toString(),
        )
        assertEquals("psa/RemoteServices/from/cid/AP-cust/Doors", RemoteCommands.requestTopic("AP-cust", "/Doors"))
        assertEquals("psa/RemoteServices/to/cid/AP-cust/#", RemoteCommands.responseTopic("AP-cust"))
    }

    @Test
    fun `lecture des reponses`() {
        fun r(service: String, s: String) = RemoteReplies.parse(service, json.parseToJsonElement(s) as JsonObject)
        assertEquals(RemoteReply.Done, r("/Doors", """{"return_code":"0"}"""))
        assertEquals(RemoteReply.InProgress(wakingUp = true), r("/Doors", """{"process_code":"901"}"""))
        assertEquals(RemoteReply.TokenRejected, r("/Doors", """{"return_code":"400","reason":"token expired"}"""))
        assertEquals(RemoteReply.Failed("Refusé : une porte est ouverte"), r("/Doors", """{"return_code":"500","resp_data":{"lock_resp_state":2}}"""))
        assertEquals(RemoteReply.Failed("La climatisation est déjà en marche"), r("/ThermalPrecond", """{"return_code":"500","resp_data":{"error":1}}"""))
        assertEquals(RemoteReply.Failed("Commande refusée (code 777)"), r("/Horn", """{"return_code":"777"}"""))
        assertEquals(null, r("/Horn", """{"vin":"x"}"""))
    }

    private fun RemoteRequest.flat() = service to parameters.toString()
}
