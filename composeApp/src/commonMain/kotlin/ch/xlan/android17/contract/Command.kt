package ch.xlan.android17.contract

import ch.xlan.android17.model.Business
import ch.xlan.android17.model.UmddJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

const val COOP_NODE = "SERV-coop"

@Serializable
data class CommandPayload(
    val command: String,
    val status: String,
    val ref: String? = null,
    val args: JsonObject? = null,
    val message: String? = null,
)

/** Requête prête à publier ; [id] permet de retrouver la réponse (son `ref`). */
data class CommandRequest(val id: String, val text: String)

data class CommandReply(val command: String, val ref: String, val ok: Boolean, val args: JsonObject?, val message: String?)

@OptIn(ExperimentalUuidApi::class, ExperimentalTime::class)
fun encodeCommand(from: String, to: String, unixTimeStamp: Long, command: String, args: JsonObject): CommandRequest {
    val envelope = Envelope(
        v = 1,
        id = Uuid.random().toString(),
        from = from,
        to = to,
        ts = Instant.fromEpochSeconds(unixTimeStamp).toString(),
        type = "command",
        payload = Json.encodeToJsonElement(
            CommandPayload.serializer(),
            CommandPayload(command, status = "pending", args = args),
        ).jsonObject,
    )
    envelope.validate()
    return CommandRequest(envelope.id, Json.encodeToString(Envelope.serializer(), envelope))
}

fun registerCommand(business: Business, unixTimeStamp: Long): CommandRequest =
    encodeCommand(business.id, COOP_NODE, unixTimeStamp, "register", buildJsonObject {
        put("bp", UmddJson.encodeToJsonElement(Business.serializer(), business))
    })

fun setStatusCommand(from: String, unixTimeStamp: Long, open: Boolean): CommandRequest =
    encodeCommand(from, COOP_NODE, unixTimeStamp, "setStatus", buildJsonObject {
        put("status", if (open) "open" else "closed")
    })

/** Réponse adressée à [node], ou `null` si le message est une requête ou concerne un autre nœud. */
fun decodeReply(text: String, node: String): Result<CommandReply?> = runCatching {
    val envelope = decodeEnvelope(text)
    if (envelope.type != "command" || envelope.to != node) return@runCatching null
    val payload = UmddJson.decodeFromJsonElement(CommandPayload.serializer(), envelope.payload)
    val ref = payload.ref ?: return@runCatching null
    when (payload.status) {
        "ok", "error" -> CommandReply(payload.command, ref, payload.status == "ok", payload.args, payload.message)
        else -> null
    }
}

fun CommandReply.arg(name: String): String? = (args?.get(name) as? JsonPrimitive)?.content
