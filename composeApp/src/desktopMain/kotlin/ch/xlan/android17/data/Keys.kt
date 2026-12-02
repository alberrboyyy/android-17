package ch.xlan.android17.data

import java.nio.ByteBuffer
import java.util.Base64
import kotlin.io.path.Path
import kotlin.io.path.exists
import kotlin.io.path.readText

// En-tête DER d'une SubjectPublicKeyInfo Ed25519 (RFC 8410), suivi des 32 octets de la clé.
private val ED25519_SPKI_PREFIX = byteArrayOf(0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00)

/**
 * Clé publique de la BP au format PEM (SubjectPublicKeyInfo), exigée par le contrat bp.
 * Convertie depuis la clé OpenSSH du projet, `.ssh/id_ed25519.pub`.
 */
fun loadPublicKey(): String {
    val file = listOf(Path(".ssh", "id_ed25519.pub"), Path("..", ".ssh", "id_ed25519.pub")).firstOrNull { it.exists() }
        ?: error("Clé publique introuvable : .ssh/id_ed25519.pub")
    val fields = file.readText().trim().split(Regex("\\s+"))
    require(fields.size >= 2 && fields[0] == "ssh-ed25519") { "$file n'est pas une clé ssh-ed25519" }

    // Blob OpenSSH : deux champs préfixés par leur longueur, le type puis la clé.
    val blob = ByteBuffer.wrap(Base64.getDecoder().decode(fields[1]))
    val type = ByteArray(blob.int).also(blob::get).decodeToString()
    val key = ByteArray(blob.int).also(blob::get)
    require(type == "ssh-ed25519" && key.size == 32) { "$file : clé ed25519 invalide" }

    val body = Base64.getEncoder().encodeToString(ED25519_SPKI_PREFIX + key)
    return "-----BEGIN PUBLIC KEY-----\n$body\n-----END PUBLIC KEY-----\n"
}
