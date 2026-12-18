package com.lilyan.geotpeu.data.remote

import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Primitives du jeton logiciel OTP (inWebo) utilisé par Stellantis, portées de
 * psa_car_controller / Home Assistant stellantis_vehicles (client/psa/otp).
 *
 * Particularités du protocole :
 * - RSA 1024 bits, exposant public 0x11, bourrage OAEP SHA-256 (MGF1 SHA-256, label vide) ;
 * - le serveur « signe » certaines valeurs : on les déchiffre avec l'exposant PUBLIC ;
 * - base 36 maison : alphabet a-z puis 0-9, chiffre de poids faible EN PREMIER.
 * Tout est déterministe si on fournit l'aléa, ce qui permet de tester contre les vecteurs de référence.
 */
internal object OtpCrypto {
    val EXPONENT: BigInteger = BigInteger.valueOf(0x11)
    private const val H_LEN = 32

    fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)
    fun sha256Hex(text: String): String = sha256(text.toByteArray(Charsets.UTF_8)).hex()

    /** Clé « KMA » : SHA-256(pin;serial), 32 premiers caractères hexadécimaux (16 octets AES). */
    fun kma(pin: String, serial: String): String = sha256Hex("$pin;$serial").take(32)

    fun aesEcbEncrypt(keyHex: String, data: ByteArray): ByteArray = aes(Cipher.ENCRYPT_MODE, keyHex, data)
    fun aesEcbDecrypt(keyHex: String, data: ByteArray): ByteArray = aes(Cipher.DECRYPT_MODE, keyHex, data)

    // ECB sans bourrage : imposé par le protocole inWebo (blocs de 16 octets isolés), pas un choix de conception.
    @android.annotation.SuppressLint("GetInstance")
    private fun aes(mode: Int, keyHex: String, data: ByteArray): ByteArray =
        Cipher.getInstance("AES/ECB/NoPadding").run {
            init(mode, SecretKeySpec(keyHex.unhex(), "AES"))
            doFinal(data)
        }

    /** Chiffrement RSA-OAEP SHA-256 avec la clé publique (modulus hexadécimal, e = 0x11). */
    fun oaepEncrypt(modulusHex: String, message: ByteArray, seed: ByteArray = random(H_LEN)): ByteArray {
        val n = BigInteger(modulusHex, 16)
        val k = (n.bitLength() + 7) / 8
        require(message.size <= k - 2 * H_LEN - 2) { "message trop long pour OAEP" }
        val lHash = sha256(ByteArray(0))
        val db = lHash + ByteArray(k - message.size - 2 * H_LEN - 2) + byteArrayOf(1) + message
        val maskedDb = db xor mgf1(seed, k - H_LEN - 1)
        val maskedSeed = seed xor mgf1(maskedDb, H_LEN)
        val em = byteArrayOf(0) + maskedSeed + maskedDb
        return BigInteger(1, em).modPow(EXPONENT, n).toFixed(k)
    }

    /**
     * « decode_oaep » du protocole : chaque bloc de 128 octets est élevé à l'exposant public,
     * puis débourré OAEP. Le résultat des blocs est concaténé (en hexadécimal).
     */
    fun decodeOaep(encryptedHex: String, modulusHex: String): String {
        val n = BigInteger(modulusHex, 16)
        val k = (n.bitLength() + 7) / 8
        val enc = encryptedHex.unhex()
        return enc.toList().chunked(128).joinToString("") { block ->
            val em = BigInteger(1, block.toByteArray()).modPow(EXPONENT, n).toFixed(k)
            oaepUnpad(em).hex()
        }
    }

    private fun oaepUnpad(em: ByteArray): ByteArray {
        val maskedSeed = em.copyOfRange(1, H_LEN + 1)
        val maskedDb = em.copyOfRange(H_LEN + 1, em.size)
        val seed = maskedSeed xor mgf1(maskedDb, H_LEN)
        val db = maskedDb xor mgf1(seed, em.size - H_LEN - 1)
        val lHashOk = db.copyOfRange(0, H_LEN).contentEquals(sha256(ByteArray(0)))
        val one = (H_LEN until db.size).firstOrNull { db[it] == 1.toByte() }
        require(em[0] == 0.toByte() && lHashOk && one != null && (H_LEN until one).all { db[it] == 0.toByte() }) {
            "Déchiffrement OAEP invalide"
        }
        return db.copyOfRange(one + 1, db.size)
    }

    private fun mgf1(seed: ByteArray, length: Int): ByteArray {
        val out = ArrayList<Byte>(length + H_LEN)
        var counter = 0
        while (out.size < length) {
            val c = byteArrayOf((counter ushr 24).toByte(), (counter ushr 16).toByte(), (counter ushr 8).toByte(), counter.toByte())
            out.addAll(sha256(seed + c).toList())
            counter++
        }
        return out.subList(0, length).toByteArray()
    }

    /** Code OTP final : SHA-256(K1:defi:secval) → entier sur 38 bits → base 36 maison. */
    fun otpCode(k1: String, defi: String, secval: String): String {
        val h = sha256("$k1:$defi:$secval".toByteArray(Charsets.UTF_8))
        val a = ((h[0].u() shl 24) or (h[1].u() shl 16) or (h[2].u() shl 8) or h[3].u()) and 0xfffffff
        val b = ((h[4].u() shl 24) or (h[5].u() shl 16) or (h[6].u() shl 8) or h[7].u()) and 1023
        return base36(a.toLong() * 1024 + b)
    }

    private const val ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789"

    /** Chiffre de poids faible en premier, comme le code de référence. */
    fun base36(value: Long): String {
        if (value == 0L) return "a"
        var n = value
        return buildString {
            while (n > 0) {
                append(ALPHABET[(n % 36).toInt()])
                n /= 36
            }
        }
    }

    fun random(size: Int): ByteArray = ByteArray(size).also { SecureRandom().nextBytes(it) }
    fun randomHex(bytes: Int): String = random(bytes).hex()

    private fun Byte.u(): Int = toInt() and 0xff
    private infix fun ByteArray.xor(other: ByteArray) = ByteArray(size) { (this[it].toInt() xor other[it].toInt()).toByte() }
    private fun BigInteger.toFixed(k: Int): ByteArray {
        val raw = toByteArray().let { if (it.size > k) it.copyOfRange(it.size - k, it.size) else it }
        return ByteArray(k - raw.size) + raw
    }
}

internal fun ByteArray.hex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }
internal fun String.unhex(): ByteArray = ByteArray(length / 2) { substring(it * 2, it * 2 + 2).toInt(16).toByte() }
