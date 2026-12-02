package ch.xlan.android17.time

import ch.xlan.android17.contract.decodeTimestamp
import com.hivemq.client.mqtt.MqttClient
import com.hivemq.client.mqtt.datatypes.MqttQos
import com.hivemq.client.mqtt.mqtt3.Mqtt3AsyncClient
import com.hivemq.client.mqtt.mqtt3.message.publish.Mqtt3Publish
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import java.util.concurrent.CompletableFuture

class MqttTimeSource(private val config: MqttConfig, private val node: String) {
    private val _state = MutableStateFlow<ClockState>(ClockState.Connecting)
    val state: StateFlow<ClockState> = _state.asStateFlow()

    private val listeners = mutableListOf<Pair<String, (String) -> Unit>>()

    private val client: Mqtt3AsyncClient = MqttClient.builder()
        .useMqttVersion3()
        .identifier("android17-backoffice-${UUID.randomUUID()}")
        .serverHost(config.host)
        .serverPort(config.port)
        .automaticReconnectWithDefaultConfig()
        .addConnectedListener { subscribe() }
        .addDisconnectedListener { context ->
            _state.value = ClockState.Unavailable(context.cause.message ?: "déconnecté du broker")
        }
        .buildAsync()

    fun start() {
        client.connectWith()
            .simpleAuth()
            .username(config.user)
            .password(config.password.toByteArray())
            .applySimpleAuth()
            .send()
    }

    fun stop() {
        client.disconnect()
    }

    fun listen(topic: String, onText: (String) -> Unit) {
        listeners += topic to onText
    }

    fun publish(topic: String, text: String, qos: MqttQos = MqttQos.AT_MOST_ONCE): CompletableFuture<*> =
        client.publishWith()
            .topic(topic)
            .qos(qos)
            .payload(text.toByteArray())
            .send()
            .whenComplete { _, error ->
                if (error != null) System.err.println("Publication impossible sur $topic (${error.message}) : ${text.take(200)}")
            }

    private fun subscribe() {
        client.subscribeWith()
            .topicFilter(config.topic)
            .qos(MqttQos.AT_MOST_ONCE)
            .callback(::onMessage)
            .send()
        listeners.forEach { (topic, onText) ->
            client.subscribeWith()
                .topicFilter(topic)
                .qos(MqttQos.AT_LEAST_ONCE)
                .callback { onText(it.payloadAsBytes.decodeToString()) }
                .send()
        }
    }

    private fun onMessage(publish: Mqtt3Publish) {
        val text = publish.payloadAsBytes.decodeToString()
        decodeTimestamp(text, node)
            .onSuccess { _state.value = ClockState.Synced(it) }
            .onFailure { System.err.println("Message ignoré sur ${publish.topic} (${it.message?.lineSequence()?.first()}) : $text") }
    }
}
