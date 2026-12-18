package com.lilyan.geotpeu.data.remote

import kotlinx.serialization.Serializable
import org.w3c.dom.Element
import javax.xml.parsers.DocumentBuilderFactory

/**
 * État du jeton logiciel OTP, à conserver chiffré entre deux lancements (équivalent du otp.bin
 * de psa_car_controller). Contient le PIN : il sert à chaque génération de code.
 */
@Serializable
data class OtpState(
    val deviceId: String,
    val alea: String,
    val pin: String,
    val kfact: String? = null,
    val kiw: String? = null,
    val id: String = "",
    val tsync: String = "0",
    val k0: String = "",
    val k1: String = "",
    val secId: String = "",
    val secVal: String = "",
    /** Dernière action du protocole : « synchro » après l'activation, et le PIN entre alors dans R2. */
    val action: String = "",
) {
    val serial: String get() = "$deviceId/_/$alea"
    val kma: String get() = OtpCrypto.kma(pin, serial)
}

/** Jeton logiciel : activation puis génération de codes. Interface pour simuler le serveur en test. */
interface OtpEngine {
    suspend fun activate(smsCode: String, pin: String, deviceId: String): OtpState
    suspend fun nextCode(state: OtpState): Pair<String, OtpState>
}

/** Requête GET vers otp.mpsa.com/iwws/MAC : paramètres → XML brut. Injectable pour les tests. */
fun interface OtpTransport {
    suspend fun get(params: Map<String, String>): String
}

/**
 * Protocole inWebo (otp.mpsa.com) porté de psa_car_controller / HA stellantis_vehicles (otp.py).
 * Activation : ActionSetup (code SMS) puis ActionFinalize (PIN chiffré), puis échange « ms » d'un secret.
 * Génération : ActionSetup (défi) puis ActionFinalize → « defi » → code OTP à usage unique.
 */
class InWeboOtp(
    private val transport: OtpTransport,
    /** Graine OAEP (32 octets) et aléa de l'appareil : injectables pour rejouer les vecteurs de référence. */
    private val oaepSeed: () -> ByteArray = { OtpCrypto.random(32) },
    private val newAlea: () -> String = { OtpCrypto.randomHex(16) },
) : OtpEngine {

    override suspend fun activate(smsCode: String, pin: String, deviceId: String): OtpState =
        activate(smsCode, pin, deviceId, OtpCrypto.random(16))

    /** Active le jeton avec le code SMS et le PIN. Renvoie l'état à conserver. */
    suspend fun activate(
        smsCode: String,
        pin: String,
        deviceId: String,
        random16: ByteArray,
    ): OtpState {
        var st = OtpState(deviceId = deviceId, alea = newAlea(), pin = pin)

        val setup = call(base(st, "ActionSetup", MODE_ACTIVATE) + ("code" to smsCode), "ActionSetup")
        val kfact = setup.require("Kfact")
        st = st.copy(kfact = kfact, kiw = OtpCrypto.decodeOaep(setup.require("Kiw"), kfact))

        val r0 = responses("", st.k0, st.k1, st.serial, st.pin, st.action)
        val finalize = call(
            base(st, "ActionFinalize", MODE_ACTIVATE) + mapOf(
                "lang" to "fr", "ack" to "",
                "serial" to st.serial, "code" to smsCode,
                "Kma" to OtpCrypto.oaepEncrypt(st.kiw!!, st.kma.unhex(), oaepSeed()).hex(),
                "pin" to OtpCrypto.oaepEncrypt(st.kiw!!, pin.toByteArray(Charsets.UTF_8), oaepSeed()).hex(),
                "name" to DEVICE_NAME,
            ) + r0,
            "ActionFinalize",
        )
        st = synchro(st, finalize)

        val msN = finalize["ms_n"]
        if (msN.isNullOrBlank() || msN == "0") return st
        require(msN.toInt() <= 1) { "Plusieurs secrets « ms » : non pris en charge" }
        // Échange d'un secret aléatoire, chiffré pour le serveur et gardé chiffré (AES/KMA) de notre côté.
        val tempModulus = OtpCrypto.decodeOaep(finalize.require("ms_key"), kfact)
        st = st.copy(
            action = "synchro",
            secVal = OtpCrypto.aesEcbEncrypt(st.kma, random16).hex(),
            secId = finalize.require("s_id"),
        )
        val challenge = finalize.require("challenge")
        val ms = call(
            mapOf(
                "action" to "ActionFinalize", "mode" to MODE_MS,
                "ms_id0" to finalize.require("ms_id"),
                "ms_val0" to OtpCrypto.oaepEncrypt(tempModulus, random16, oaepSeed()).hex(),
                "macid" to MAC_ID, "id" to st.id, "lastsync" to st.tsync, "ms_n" to "1",
            ) + responses(challenge, st.k0, st.k1, st.serial, st.pin, st.action),
            "ActionFinalize",
        )
        return synchro(st, ms)
    }

    /** Génère un code OTP. Renvoie le code et le nouvel état (à sauvegarder). Coûte un des ~6 codes du jour. */
    override suspend fun nextCode(state: OtpState): Pair<String, OtpState> {
        var st = state
        var defi: String
        var round = 0
        do {
            val setup = call(base(st, "ActionSetup", MODE_OTP) + ("sid" to st.secId), "ActionSetup")
            val challenge = setup.require("challenge")
            val finalize = call(
                base(st, "ActionFinalize", MODE_OTP) + mapOf("lang" to "fr", "ack" to "", "keytype" to "0", "sid" to st.secId) +
                    responses(challenge, st.k0, st.k1, st.serial, st.pin, st.action),
                "ActionFinalize",
            )
            st = synchro(st, finalize)
            defi = finalize.require("defi")
            round++
            // « J » présent : le serveur demande un second tour (OTP_TWICE dans le code de référence).
        } while ("J" in finalize && round < 2)
        return OtpCrypto.otpCode(st.k1, defi, st.secVal) to st
    }

    private suspend fun call(params: Map<String, String>, root: String): Map<String, String> {
        val xml = parse(transport.get(params), root)
        if (xml["err"] != "OK") throw OtpException(xml["err"] ?: "réponse OTP invalide")
        return xml
    }

    private fun base(st: OtpState, action: String, mode: String) = mapOf(
        "action" to action, "mode" to mode, "id" to st.id, "lastsync" to st.tsync,
        "version" to "Generator-1.0/0.2.11", "macid" to MAC_ID,
    )

    /** Mise à jour de l'état depuis une réponse (IWData.synchro) : seuls les champs utiles. */
    private fun synchro(st: OtpState, x: Map<String, String>): OtpState {
        var s = st
        x["id"]?.takeIf { it.isNotEmpty() }?.let { s = s.copy(id = it) }
        x["K0"]?.takeIf { it.isNotEmpty() }?.let { s = s.copy(k0 = OtpCrypto.aesEcbDecrypt(s.kma, it.unhex()).hex()) }
        x["K1"]?.takeIf { it.isNotEmpty() }?.let { s = s.copy(k1 = OtpCrypto.aesEcbDecrypt(s.kma, it.unhex()).hex()) }
        x["dK1"]?.takeIf { it.isNotEmpty() }?.let { s = s.copy(k1 = OtpCrypto.sha256Hex("${s.k1};$it").take(32)) }
        if (!x["s_n"].isNullOrEmpty()) x["Tsync"]?.let { s = s.copy(tsync = it) }
        return s
    }

    private fun Map<String, String>.require(key: String) = this[key] ?: throw OtpException("champ « $key » absent")

    companion object {
        private const val MAC_ID = "bb8e981582b0f31353108fb020bead1c"
        private const val MODE_ACTIVATE = "activate"
        private const val MODE_OTP = "otp"
        private const val MODE_MS = "ms"
        private const val DEVICE_NAME = "Android SDK built for x86_64 / UNKNOWN"

        /** Réponses au défi : SHA-256 de « défi;K0;serial », « défi;K0;K1 », « défi;K0; » (+ PIN en synchro). */
        fun responses(challenge: String, k0: String, k1: String, serial: String, pin: String, action: String) = mapOf(
            "R0" to OtpCrypto.sha256Hex("$challenge;$k0;$serial"),
            "R1" to OtpCrypto.sha256Hex("$challenge;$k0;$k1"),
            "R2" to OtpCrypto.sha256Hex("$challenge;$k0;" + if (action == "synchro") pin else ""),
        )

        /** XML plat <Racine><cle>valeur</cle>…</Racine> → map (premier élément de chaque nom). */
        fun parse(raw: String, root: String): Map<String, String> {
            val body = raw.substringAfter("?>", raw).trim()
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(body.byteInputStream())
            val el = doc.documentElement
            if (el.tagName != root) throw OtpException("réponse OTP inattendue : ${el.tagName}")
            val out = LinkedHashMap<String, String>()
            val children = el.childNodes
            for (i in 0 until children.length) {
                val c = children.item(i) as? Element ?: continue
                out.putIfAbsent(c.tagName, c.textContent.trim())
            }
            return out
        }
    }
}

class OtpException(message: String) : Exception(message)
