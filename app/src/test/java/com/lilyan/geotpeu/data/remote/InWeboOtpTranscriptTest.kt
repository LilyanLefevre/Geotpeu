package com.lilyan.geotpeu.data.remote

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Rejoue un dialogue complet (activation, échange « ms », génération d'un code) enregistré avec le code
 * de référence Python face à un faux serveur inWebo. Le portage doit envoyer exactement les mêmes requêtes
 * et obtenir le même code OTP. Aucune requête réseau.
 */
class InWeboOtpTranscriptTest {
    private val t = Json.parseToJsonElement(javaClass.classLoader!!.getResource("otp_transcript.json")!!.readText()).jsonObject
    private fun s(key: String) = t[key]!!.jsonPrimitive.content

    @Test
    fun `activation puis code OTP identiques a la reference`() = runBlocking {
        val responses = t["responses"]!!.jsonArray.map { it.jsonPrimitive.content }
        val expected = t["requests"]!!.jsonArray.map { r -> (r as JsonObject).mapValues { it.value.jsonPrimitive.content } }
        val sent = mutableListOf<Map<String, String>>()
        val otp = InWeboOtp(
            transport = { params -> sent += params; responses[sent.size - 1] },
            oaepSeed = { s("seed").unhex() },
            newAlea = { s("alea") },
        )

        val state = otp.activate(s("sms"), s("pin"), s("deviceId"), random16 = s("random16").unhex())
        val (code, after) = otp.nextCode(state)

        assertEquals(expected.size, sent.size)
        expected.zip(sent).forEachIndexed { i, (exp, got) -> assertEquals("requête ${i + 1}", exp, got) }
        assertEquals(s("code"), code)
        val st = t["state"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content }
        assertEquals(st["kiw"], state.kiw)
        assertEquals(st["secId"], after.secId)
        assertEquals(st["secVal"], after.secVal)
        assertEquals(st["k0"], after.k0)
        assertEquals(st["k1"], after.k1)
        assertEquals(st["id"], after.id)
        assertEquals(st["tsync"], after.tsync)
    }
}
