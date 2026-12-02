package ch.xlan.android17

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import ch.xlan.android17.contract.CommandRequest
import ch.xlan.android17.contract.LogLevel
import ch.xlan.android17.contract.arg
import ch.xlan.android17.contract.decodeReply
import ch.xlan.android17.contract.encodeLog
import ch.xlan.android17.contract.registerCommand
import ch.xlan.android17.contract.setStatusCommand
import ch.xlan.android17.data.android17
import ch.xlan.android17.data.businessFile
import ch.xlan.android17.data.readClipboardText
import ch.xlan.android17.data.saveBusiness
import ch.xlan.android17.model.isOpenAt
import ch.xlan.android17.time.ClockState
import ch.xlan.android17.time.MqttConfig
import ch.xlan.android17.time.MqttTimeSource
import ch.xlan.android17.time.weekTime
import com.hivemq.client.mqtt.datatypes.MqttQos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

fun main() {
    val business = android17()

    val config = MqttConfig.load()
    val mqtt = config.getOrNull()
    val timeSource = mqtt?.let { MqttTimeSource(it, business.id) }
    val clockFlow = timeSource?.state
        ?: MutableStateFlow(ClockState.Unavailable(config.exceptionOrNull()?.message ?: "configuration MQTT invalide"))

    val pending = ConcurrentHashMap.newKeySet<String>()
    val coopStatus = MutableStateFlow<String?>(null)

    fun sendToCoop(request: CommandRequest) =
        timeSource?.publish(mqtt.coopTopic, request.text, MqttQos.AT_LEAST_ONCE).also { pending += request.id }

    if (timeSource != null) {
        timeSource.listen(mqtt.coopTopic) { text ->
            val reply = decodeReply(text, business.id).getOrNull() ?: return@listen
            if (!pending.remove(reply.ref)) return@listen
            coopStatus.value = when {
                !reply.ok -> "erreur ${reply.command} : ${reply.message ?: "sans message"}"
                reply.command == "setStatusReply" -> if (reply.arg("status") == "open") "ouverte" else "fermée"
                else -> "enregistrée"
            }
        }
        timeSource.start()
    }

    application {
        val clock by clockFlow.collectAsState()
        val coop by coopStatus.collectAsState()

        LaunchedEffect(Unit) {
            if (timeSource == null) return@LaunchedEffect
            var registered = false
            clockFlow.filterIsInstance<ClockState.Synced>()
                .map { it.unixTimeStamp to business.isOpenAt(weekTime(it.unixTimeStamp)) }
                .distinctUntilChangedBy { it.second }
                .collect { (unixTimeStamp, open) ->
                    val text = "${business.name} est ${if (open) "ouvert" else "fermé"}"
                    timeSource.publish(mqtt.logTopic, encodeLog(business.id, unixTimeStamp, LogLevel.Info, text))
                    if (!registered) {
                        sendToCoop(registerCommand(business, unixTimeStamp))
                        registered = true
                    }
                    sendToCoop(setStatusCommand(business.id, unixTimeStamp, open))
                }
        }

        Window(
            onCloseRequest = {
                (clock as? ClockState.Synced)?.let { synced ->
                    runCatching {
                        sendToCoop(setStatusCommand(business.id, synced.unixTimeStamp, open = false))
                            ?.get(2, TimeUnit.SECONDS)
                    }
                }
                timeSource?.stop()
                exitApplication()
            },
            title = "Android 17",
            state = rememberWindowState(width = 900.dp, height = 800.dp),
        ) {
            App(
                business,
                clock,
                coop,
                onExport = {
                    saveBusiness(it)
                    businessFile.toString()
                },
                onImport = ::readClipboardText,
            )
        }
    }
}
