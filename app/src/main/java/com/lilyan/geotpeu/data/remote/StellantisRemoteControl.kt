package com.lilyan.geotpeu.data.remote

import com.lilyan.geotpeu.data.RemoteSession
import com.lilyan.geotpeu.data.SessionStore
import com.lilyan.geotpeu.data.StatusDto
import com.lilyan.geotpeu.domain.CommandError
import com.lilyan.geotpeu.domain.CommandProgress
import com.lilyan.geotpeu.domain.RemoteStatus
import com.lilyan.geotpeu.domain.VehicleCommand
import com.lilyan.geotpeu.domain.VehicleControl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant

/** Accès aux appels HTTP, injectable pour les tests (pas de réseau). */
interface RemoteBackend {
    suspend fun customerId(): String
    suspend fun requestSms()
    suspend fun tokenWithOtp(otp: String): MqttTokenResponse
    suspend fun refreshToken(refreshToken: String): MqttTokenResponse?
}

class HttpRemoteBackend(private val api: RemoteApi) : RemoteBackend {
    override suspend fun customerId() = api.customerId()
    override suspend fun requestSms() = api.requestSms()
    override suspend fun tokenWithOtp(otp: String) = api.tokenWithOtp(otp)
    override suspend fun refreshToken(refreshToken: String) = api.refreshToken(refreshToken)
}

/**
 * Commandes à distance Stellantis : activation (SMS + PIN → jeton OTP), tokens MQTT, envoi et attente
 * de la réponse de la voiture. Une commande à la fois ; tout est borné dans le temps.
 */
class StellantisRemoteControl(
    private val store: SessionStore,
    private val backend: RemoteBackend,
    private val otp: OtpEngine,
    private val channel: CommandChannel,
    private val json: Json,
    private val now: () -> Instant = Instant::now,
) : VehicleControl {

    override val status: Flow<RemoteStatus> = store.session.map { s ->
        when {
            s.remote?.otp != null -> RemoteStatus.Ready
            s.remote?.smsRequested == true -> RemoteStatus.AwaitingSmsCode
            else -> RemoteStatus.NotActivated
        }
    }

    private val sending = Mutex()
    private val tokens = Mutex()

    override suspend fun requestActivationSms(): Result<Unit> = attempt {
        val customer = backend.customerId()
        backend.requestSms()
        store.update { it.copy(remote = RemoteSession(customerId = customer, smsRequested = true)) }
    }

    override suspend fun activate(smsCode: String, pin: String): Result<Unit> = attempt {
        val remote = store.current().remote ?: throw CommandError.Missing("Demande d'abord le code par SMS")
        val activated = otp.activate(smsCode.trim(), pin.trim(), deviceId = OtpCrypto.randomHex(8))
        store.update { it.copy(remote = remote.copy(otp = activated)) }
        // Premier token MQTT tout de suite : vérifie que l'activation est bonne (coûte un code OTP).
        withOtp(force = true)
    }

    override suspend fun deactivate() {
        store.update { it.copy(remote = null) }
    }

    override suspend fun send(command: VehicleCommand, progress: (CommandProgress) -> Unit): Result<Unit> = attempt {
        sending.withLock {
            pendingLock = null // un état reçu pendant une commande précédente ne compte pas pour celle-ci
            val session = store.current()
            val remote = session.remote?.takeIf { it.otp != null } ?: throw CommandError.NotActivated()
            val vin = session.vehicleVin ?: throw CommandError.Missing("Voiture pas encore identifiée : actualise d'abord")
            val status = store.lastStatus.first()?.let { runCatching { json.decodeFromString<StatusDto>(it.json) }.getOrNull() }
            val request = RemoteCommands.request(command, status)

            var reply: RemoteReply? = null
            for (attempt in 0..1) {
                val token = validToken(force = attempt > 0)
                val at = now()
                val id = RemoteCommands.correlationId(at)
                val payload = RemoteCommands.message(request, token, remote.customerId, vin, at, id).toString()
                if (attempt == 0) progress(CommandProgress.Sent)
                reply = null
                val final = channel.exchange(
                    Exchange(token, remote.customerId, vin, RemoteCommands.requestTopic(remote.customerId, request.service), payload, id, TIMEOUT_MS),
                    onReply = { data ->
                        when (val r = RemoteReplies.parse(request.service, data)) {
                            null -> false
                            is RemoteReply.InProgress -> {
                                if (r.wakingUp) progress(CommandProgress.WakingUp)
                                false
                            }
                            else -> {
                                reply = r
                                true
                            }
                        }
                    },
                    onEvent = ::recordEvent,
                )
                if (!final) throw CommandError.NoAnswer()
                if (reply != RemoteReply.TokenRejected) break // 400 : token refusé → on renvoie une fois avec un token neuf
            }
            when (val r = reply) {
                RemoteReply.Done -> recordSuccess(command)
                is RemoteReply.Failed -> throw CommandError.Refused(r.reason)
                RemoteReply.TokenRejected -> throw CommandError.Refused("Stellantis a refusé l'accès aux commandes : réactive-les")
                else -> throw CommandError.NoAnswer()
            }
        }
    }

    /** Token MQTT valide : celui en cache, sinon via refresh_token, sinon un nouveau code OTP (quota). */
    private suspend fun validToken(force: Boolean): String = tokens.withLock {
        val r = store.current().remote ?: throw CommandError.NotActivated()
        val t = now().epochSecond
        if (!force && r.mqttAccess != null && r.mqttExpiresAtEpochSec - 60 > t) return r.mqttAccess
        r.mqttRefresh?.let { refresh ->
            backend.refreshToken(refresh)?.let { token ->
                save(token)
                return token.accessToken
            }
        }
        withOtpLocked(r)
    }

    private suspend fun withOtp(force: Boolean): String = tokens.withLock {
        val r = store.current().remote ?: throw CommandError.NotActivated()
        if (!force && r.mqttAccess != null) return r.mqttAccess
        withOtpLocked(r)
    }

    private suspend fun withOtpLocked(r: RemoteSession): String {
        val t = now().epochSecond
        val recent = r.otpUses.filter { t - it < DAY_SEC }
        if (recent.size >= OTP_PER_DAY) throw CommandError.OtpQuotaReached()
        val state = r.otp ?: throw CommandError.NotActivated()
        val (code, next) = otp.nextCode(state)
        // Le nouvel état OTP est sauvé tout de suite : il est désynchronisé du serveur sinon.
        store.update { s -> s.copy(remote = s.remote?.copy(otp = next, otpUses = recent + t)) }
        val token = backend.tokenWithOtp(code)
        save(token)
        return token.accessToken
    }

    private suspend fun save(token: MqttTokenResponse) {
        val t = now().epochSecond
        store.update { s ->
            s.copy(remote = s.remote?.copy(
                mqttAccess = token.accessToken,
                mqttRefresh = token.refreshToken ?: s.remote.mqttRefresh,
                mqttExpiresAtEpochSec = t + token.expiresIn,
            ))
        }
    }

    /** Événement MQTT : on garde l'état des verrous (1/7 verrouillée, 0/3 déverrouillée). */
    private fun recordEvent(data: JsonObject) {
        val doors = data["doors_state"] as? JsonObject ?: return
        val code = (doors["doors_locking_state"] as? JsonPrimitive)?.content?.toIntOrNull() ?: return
        val lock = when (code) {
            1, 7 -> "Locked"
            0, 3 -> "Unlocked"
            else -> return
        }
        pendingLock = lock
    }

    @Volatile private var pendingLock: String? = null

    private suspend fun recordSuccess(command: VehicleCommand) {
        val t = now().epochSecond
        val lock = pendingLock ?: when (command) {
            VehicleCommand.Lock -> "Locked"
            VehicleCommand.Unlock -> "Unlocked"
            else -> null
        }
        pendingLock = null
        store.update { s ->
            s.copy(
                liveLock = lock ?: s.liveLock,
                liveLockAtEpochSec = if (lock != null) t else s.liveLockAtEpochSec,
                lastCommand = "${label(command)} · faite",
            )
        }
    }

    /** Toute erreur devient un Result.failure lisible ; l'annulation reste une annulation. */
    private suspend fun attempt(block: suspend () -> Unit): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: CommandError) {
        Result.failure(e)
    } catch (e: OtpException) {
        Result.failure(CommandError.Refused("Activation refusée : ${e.message}"))
    } catch (e: java.io.IOException) {
        Result.failure(CommandError.Network("Pas de connexion"))
    } catch (e: Exception) {
        Result.failure(CommandError.Network(e.message ?: "Erreur inattendue"))
    }

    companion object {
        /** Stellantis donne sa réponse finale jusqu'à ~2 min après la commande (réveil de la voiture). */
        const val TIMEOUT_MS = 150_000L
        const val OTP_PER_DAY = 6
        private const val DAY_SEC = 24 * 3600L

        fun label(c: VehicleCommand): String = when (c) {
            VehicleCommand.StartClimate -> "Clim démarrée"
            VehicleCommand.StopClimate -> "Clim arrêtée"
            VehicleCommand.StartCharge -> "Charge démarrée"
            VehicleCommand.StopCharge -> "Charge arrêtée"
            is VehicleCommand.ScheduleCharge -> "Charge programmée"
            VehicleCommand.Lock -> "Verrouillée"
            VehicleCommand.Unlock -> "Déverrouillée"
            VehicleCommand.Horn -> "Klaxon"
            VehicleCommand.Lights -> "Appel de phares"
            VehicleCommand.WakeUp -> "Voiture réveillée"
        }
    }
}
