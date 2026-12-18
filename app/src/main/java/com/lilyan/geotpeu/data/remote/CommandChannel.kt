package com.lilyan.geotpeu.data.remote

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttCallback
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import javax.net.ssl.SSLSocketFactory

/** Une publication et l'attente de sa réponse finale. */
data class Exchange(
    val accessToken: String,
    val customerId: String,
    val vin: String,
    val topic: String,
    val payload: String,
    val correlationId: String,
    val timeoutMs: Long,
)

/**
 * Le transport MQTT, derrière une interface : en test, un faux broker ; en vrai, Paho vers mwa.mpsa.com.
 * [onReply] reçoit chaque réponse à la commande et renvoie true quand elle est finale.
 * [onEvent] reçoit les événements de la voiture (verrous, charge…) arrivés pendant l'échange.
 * Renvoie false si aucune réponse finale n'est arrivée à temps.
 */
interface CommandChannel {
    suspend fun exchange(e: Exchange, onReply: (JsonObject) -> Boolean, onEvent: (JsonObject) -> Unit): Boolean
}

/** Connexion à la demande : on se connecte, on publie, on attend, on se déconnecte. */
class PahoCommandChannel(private val json: Json) : CommandChannel {

    override suspend fun exchange(e: Exchange, onReply: (JsonObject) -> Boolean, onEvent: (JsonObject) -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            val done = CompletableDeferred<Unit>()
            val client = MqttClient(SERVER, "geotpeu" + System.nanoTime().toString().takeLast(12), MemoryPersistence())
            client.setCallback(object : MqttCallback {
                override fun connectionLost(cause: Throwable?) {
                    done.completeExceptionally(cause ?: IllegalStateException("connexion MQTT perdue"))
                }

                override fun messageArrived(topic: String, message: MqttMessage) {
                    val data = runCatching { json.parseToJsonElement(message.payload.decodeToString()) as JsonObject }.getOrNull() ?: return
                    when {
                        topic.startsWith("psa/RemoteServices/to/cid/") -> {
                            val id = (data["correlation_id"] as? JsonPrimitive)?.content
                            if (id == e.correlationId && onReply(data)) done.complete(Unit)
                        }
                        topic.startsWith("psa/RemoteServices/events/") -> onEvent(data)
                    }
                }

                override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit
            })
            try {
                client.connect(MqttConnectOptions().apply {
                    userName = "IMA_OAUTH_ACCESS_TOKEN"
                    password = e.accessToken.toCharArray()
                    isCleanSession = true
                    keepAliveInterval = 120
                    connectionTimeout = 15
                    socketFactory = SSLSocketFactory.getDefault()
                })
                client.subscribe(RemoteCommands.responseTopic(e.customerId), 0)
                client.subscribe(RemoteCommands.eventTopic(e.vin), 0)
                client.publish(e.topic, MqttMessage(e.payload.toByteArray()).apply { qos = 0; isRetained = false })
                withTimeoutOrNull(e.timeoutMs) { done.await() } != null
            } finally {
                runCatching { if (client.isConnected) client.disconnect(2_000) }
                runCatching { client.close() }
            }
        }

    private companion object {
        const val SERVER = "ssl://mwa.mpsa.com:8885"
    }
}
