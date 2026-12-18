package com.lilyan.geotpeu.data.remote

import androidx.test.core.app.ApplicationProvider
import com.lilyan.geotpeu.data.RemoteSession
import com.lilyan.geotpeu.data.SessionStore
import com.lilyan.geotpeu.data.TextCipher
import com.lilyan.geotpeu.domain.CommandError
import com.lilyan.geotpeu.domain.CommandProgress
import com.lilyan.geotpeu.domain.RemoteStatus
import com.lilyan.geotpeu.domain.VehicleCommand
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * Logique d'envoi des commandes, avec un faux broker MQTT, un faux serveur et un faux jeton OTP.
 * Aucune commande n'atteint la voiture : on vérifie ce qui SERAIT publié et la réaction aux réponses.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StellantisRemoteControlTest {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val store = SessionStore(ApplicationProvider.getApplicationContext(), cipher = object : TextCipher {
        override fun encrypt(plain: String) = plain
        override fun decrypt(encoded: String) = encoded
    }, json = json)
    private var clock = Instant.parse("2026-12-18T15:00:00Z")

    private val backend = FakeBackend()
    private val otp = FakeOtp()
    private val channel = FakeChannel()
    private val control = StellantisRemoteControl(store, backend, otp, channel, json) { clock }

    @Before
    fun reset() = runBlocking {
        store.clear()
        store.update { it.copy(vehicleVin = "VIN0000000000TEST") }
    }

    private suspend fun activated(access: String? = "tok-1", expiresIn: Long = 600, refresh: String? = "ref-1") {
        store.update {
            it.copy(remote = RemoteSession(
                customerId = "AP-1234", otp = OtpState("dev", "alea", "1234"),
                mqttAccess = access, mqttRefresh = refresh, mqttExpiresAtEpochSec = clock.epochSecond + expiresIn,
            ))
        }
    }

    @Test
    fun `sans activation, rien n'est envoye`() = runBlocking {
        val r = control.send(VehicleCommand.Lock)
        assertTrue(r.exceptionOrNull() is CommandError.NotActivated)
        assertEquals(0, channel.exchanges.size)
    }

    @Test
    fun `activation - SMS puis code et PIN, premier token via OTP`() = runBlocking {
        assertEquals(RemoteStatus.NotActivated, control.status.first())
        assertTrue(control.requestActivationSms().isSuccess)
        assertEquals(1, backend.smsRequests)
        assertEquals(RemoteStatus.AwaitingSmsCode, control.status.first())

        assertTrue(control.activate("987654", "1234").isSuccess)
        assertEquals("987654" to "1234", otp.activatedWith)
        assertEquals(listOf("otp-1"), backend.otpTokens)
        assertEquals(RemoteStatus.Ready, control.status.first())
        assertEquals("tok-otp-1", store.current().remote?.mqttAccess)
    }

    @Test
    fun `verrouillage - message publie, reveil puis succes`() = runBlocking {
        activated()
        channel.replies = listOf("""{"process_code":"901"}""", """{"return_code":"0"}""")
        val progress = mutableListOf<CommandProgress>()

        val r = control.send(VehicleCommand.Lock) { progress += it }

        assertTrue(r.isSuccess)
        assertEquals(listOf(CommandProgress.Sent, CommandProgress.WakingUp), progress)
        val e = channel.exchanges.single()
        assertEquals("psa/RemoteServices/from/cid/AP-1234/Doors", e.topic)
        val msg = json.parseToJsonElement(e.payload).jsonObject
        assertEquals("tok-1", msg["access_token"]!!.jsonPrimitive.content)
        assertEquals("VIN0000000000TEST", msg["vin"]!!.jsonPrimitive.content)
        assertEquals("""{"action":"lock"}""", msg["req_parameters"].toString())
        assertEquals("Locked", store.current().liveLock)
    }

    @Test
    fun `token expire - on rafraichit sans consommer d'OTP`() = runBlocking {
        activated(expiresIn = -10)
        channel.replies = listOf("""{"return_code":"0"}""")
        assertTrue(control.send(VehicleCommand.Horn).isSuccess)
        assertEquals(listOf("ref-1"), backend.refreshed)
        assertEquals(0, otp.codes)
        assertEquals("tok-ref-1", json.parseToJsonElement(channel.exchanges.single().payload).jsonObject["access_token"]!!.jsonPrimitive.content)
    }

    @Test
    fun `refresh refuse - code OTP, dans la limite de 6 par jour`() = runBlocking {
        activated(access = null, refresh = null)
        store.update { s -> s.copy(remote = s.remote!!.copy(otpUses = List(6) { clock.epochSecond - 60 })) }
        val r = control.send(VehicleCommand.Lights)
        assertTrue(r.exceptionOrNull() is CommandError.OtpQuotaReached)
        assertEquals(0, otp.codes)
        assertEquals(0, channel.exchanges.size)
    }

    @Test
    fun `reponse 400 - token neuf et un seul renvoi`() = runBlocking {
        activated()
        backend.refreshResult = null // refresh refusé → OTP
        channel.replies = listOf("""{"return_code":"400","reason":"expired"}""", """{"return_code":"0"}""")
        assertTrue(control.send(VehicleCommand.WakeUp).isSuccess)
        assertEquals(2, channel.exchanges.size)
        assertEquals(1, otp.codes)
    }

    @Test
    fun `refus et absence de reponse`() = runBlocking {
        activated()
        channel.replies = listOf("""{"return_code":"500","resp_data":{"lock_resp_state":2}}""")
        assertEquals("Refusé : une porte est ouverte", control.send(VehicleCommand.Lock).exceptionOrNull()?.message)
        channel.replies = emptyList()
        assertTrue(control.send(VehicleCommand.Lock).exceptionOrNull() is CommandError.NoAnswer)
    }

    @Test
    fun `charge sans heure programmee connue - refusee avant tout envoi`() = runBlocking {
        activated()
        assertTrue(control.send(VehicleCommand.StartCharge).exceptionOrNull() is CommandError.Missing)
        assertEquals(0, channel.exchanges.size)
    }

    private class FakeBackend : RemoteBackend {
        var smsRequests = 0
        val otpTokens = mutableListOf<String>()
        val refreshed = mutableListOf<String>()
        var refreshResult: ((String) -> MqttTokenResponse?)? = { MqttTokenResponse("tok-$it", "ref-2", 900) }
        override suspend fun customerId() = "AP-1234"
        override suspend fun requestSms() { smsRequests++ }
        override suspend fun tokenWithOtp(otp: String): MqttTokenResponse {
            otpTokens += otp
            return MqttTokenResponse("tok-$otp", "ref-otp", 900)
        }
        override suspend fun refreshToken(refreshToken: String): MqttTokenResponse? {
            refreshed += refreshToken
            return refreshResult?.invoke(refreshToken)
        }
    }

    private class FakeOtp : OtpEngine {
        var activatedWith: Pair<String, String>? = null
        var codes = 0
        override suspend fun activate(smsCode: String, pin: String, deviceId: String): OtpState {
            activatedWith = smsCode to pin
            return OtpState(deviceId, "alea", pin, secId = "sec")
        }
        override suspend fun nextCode(state: OtpState): Pair<String, OtpState> {
            codes++
            return "otp-$codes" to state.copy(k1 = "k1-$codes")
        }
    }

    /** Faux broker : enregistre chaque échange et rejoue des réponses (une par échange, ou toutes au premier). */
    private class FakeChannel : CommandChannel {
        val exchanges = mutableListOf<Exchange>()
        var replies: List<String> = emptyList()
        override suspend fun exchange(e: Exchange, onReply: (JsonObject) -> Boolean, onEvent: (JsonObject) -> Unit): Boolean {
            exchanges += e
            onEvent(Json.parseToJsonElement("""{"doors_state":{"doors_locking_state":1}}""") as JsonObject)
            while (replies.isNotEmpty()) {
                val next = Json.parseToJsonElement(replies.first()) as JsonObject
                replies = replies.drop(1)
                if (onReply(next)) return true
            }
            return false
        }
    }
}
