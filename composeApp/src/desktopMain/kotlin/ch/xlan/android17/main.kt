package ch.xlan.android17

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import ch.xlan.android17.contract.LogLevel
import ch.xlan.android17.contract.encodeLog
import ch.xlan.android17.data.android17
import ch.xlan.android17.data.businessFile
import ch.xlan.android17.data.readClipboardText
import ch.xlan.android17.data.saveBusiness
import ch.xlan.android17.model.isOpenAt
import ch.xlan.android17.time.ClockState
import ch.xlan.android17.time.MqttConfig
import ch.xlan.android17.time.MqttTimeSource
import ch.xlan.android17.time.weekTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map

fun main() {
    val business = android17()

    val config = MqttConfig.load()
    val timeSource = config.getOrNull()?.let { MqttTimeSource(it, business.id) }?.apply { start() }
    val clockFlow = timeSource?.state
        ?: MutableStateFlow(ClockState.Unavailable(config.exceptionOrNull()?.message ?: "configuration MQTT invalide"))

    application {
        val clock by clockFlow.collectAsState()

        LaunchedEffect(Unit) {
            val logTopic = config.getOrNull()?.logTopic ?: return@LaunchedEffect
            clockFlow.filterIsInstance<ClockState.Synced>()
                .map { it.unixTimeStamp to business.isOpenAt(weekTime(it.unixTimeStamp)) }
                .distinctUntilChangedBy { it.second }
                .collect { (unixTimeStamp, open) ->
                    val text = "${business.name} est ${if (open) "ouvert" else "fermé"}"
                    timeSource?.publish(logTopic, encodeLog(business.id, unixTimeStamp, LogLevel.Info, text))
                }
        }

        Window(
            onCloseRequest = {
                timeSource?.stop()
                exitApplication()
            },
            title = "Android 17",
            state = rememberWindowState(width = 900.dp, height = 800.dp),
        ) {
            App(
                business,
                clock,
                onExport = {
                    saveBusiness(it)
                    businessFile.toString()
                },
                onImport = ::readClipboardText,
            )
        }
    }
}
