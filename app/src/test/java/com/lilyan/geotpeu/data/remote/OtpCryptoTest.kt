package com.lilyan.geotpeu.data.remote

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Vecteurs générés par le code de référence (Home Assistant stellantis_vehicles, client/psa/otp,
 * pycryptodome 3.20) avec un aléa fixé : voir docs/remote-commands.md. Aucune requête réseau.
 */
class OtpCryptoTest {
    private val v = Json.parseToJsonElement(javaClass.classLoader!!.getResource("otp_vectors.json")!!.readText()).jsonObject
    private fun s(path: String): String {
        val parts = path.split(".")
        var e = v[parts[0]]!!
        parts.drop(1).forEach { e = e.jsonObject[it]!! }
        return e.jsonPrimitive.content
    }

    @Test
    fun `OAEP chiffre comme la reference, a alea fixe`() {
        val seed = ByteArray(32) { v["oaepEncrypt"]!!.jsonObject["seedByte"]!!.jsonPrimitive.int.toByte() }
        val c = OtpCrypto.oaepEncrypt(s("rsa.n"), s("oaepEncrypt.message").unhex(), seed)
        assertEquals(s("oaepEncrypt.ciphertext"), c.hex())
    }

    @Test
    fun `decode_oaep avec l'exposant public`() {
        assertEquals(s("decodeOaep.plaintext"), OtpCrypto.decodeOaep(s("decodeOaep.block"), s("rsa.n")))
    }

    @Test
    fun `kma et AES ECB`() {
        assertEquals(s("kma.kma"), OtpCrypto.kma(s("kma.pin"), s("kma.serial")))
        assertEquals(s("aes.cipher"), OtpCrypto.aesEcbEncrypt(s("aes.key"), s("aes.plain").unhex()).hex())
        assertEquals(s("aes.plain"), OtpCrypto.aesEcbDecrypt(s("aes.key"), s("aes.cipher").unhex()).hex())
    }

    @Test
    fun `base 36 maison, poids faible en premier`() {
        v["base36"]!!.jsonArray.forEach {
            val o = it.jsonObject
            assertEquals(o["s"]!!.jsonPrimitive.content, OtpCrypto.base36(o["n"]!!.jsonPrimitive.long))
        }
    }

    @Test
    fun `code OTP final`() {
        v["otpCode"]!!.jsonArray.forEach {
            val o = it.jsonObject
            val code = OtpCrypto.otpCode(o["k1"]!!.jsonPrimitive.content, o["defi"]!!.jsonPrimitive.content, o["secval"]!!.jsonPrimitive.content)
            assertEquals(o["code"]!!.jsonPrimitive.content, code)
        }
    }

    @Test
    fun `reponses au defi R0 R1 R2`() {
        listOf("activate" to "", "synchro" to "synchro").forEach { (key, action) ->
            val r = InWeboOtp.responses(s("r.challenge"), s("r.k0"), s("r.k1"), s("r.serial"), s("r.pin"), action)
            assertEquals(s("r.$key.R0"), r["R0"])
            assertEquals(s("r.$key.R1"), r["R1"])
            assertEquals(s("r.$key.R2"), r["R2"])
        }
    }
}
