package ch.xlan.android17.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@Serializable
enum class LogLevel {
    @SerialName("info") Info,
    @SerialName("warn") Warn,
    @SerialName("error") Error,
}

@Serializable
data class LogPayload(
    val level: LogLevel,
    val text: String,
)

@OptIn(ExperimentalUuidApi::class, ExperimentalTime::class)
fun encodeLog(from: String, unixTimeStamp: Long, level: LogLevel, text: String): String {
    require(text.isNotEmpty()) { "text est vide" }
    val envelope = Envelope(
        v = 1,
        id = Uuid.random().toString(),
        from = from,
        to = "*",
        ts = Instant.fromEpochSeconds(unixTimeStamp).toString(),
        type = "log",
        payload = Json.encodeToJsonElement(LogPayload.serializer(), LogPayload(level, text)).jsonObject,
    )
    envelope.validate()
    return Json.encodeToString(Envelope.serializer(), envelope)
}
