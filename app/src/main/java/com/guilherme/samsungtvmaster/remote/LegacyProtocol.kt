package com.guilherme.samsungtvmaster.remote

import com.guilherme.samsungtvmaster.core.RemoteKey

sealed interface LegacyResponse {
    data class AccessGranted(val tvName: String) : LegacyResponse
    data class AccessDenied(val tvName: String) : LegacyResponse
    data class AuthorizationCancelled(val tvName: String) : LegacyResponse
    data class AuthorizationPending(val tvName: String) : LegacyResponse
    data class ControlAccepted(val tvName: String) : LegacyResponse
    data class Unknown(val code: Int, val tvName: String, val payloadHex: String) : LegacyResponse
    data class Malformed(val detail: String) : LegacyResponse
}

/**
 * Codificação do protocolo legado Samsung (porta TCP 55000), compatível com o
 * que projetos abertos como o samsungctl falam com TVs de 2014/2015.
 *
 * Handshake:
 *   00 00 00 + [len][00][payload]  (payload "cru", não base64)
 *   payload = 64 00 + str(description) + str(id) + str(name)
 * onde str(v) = [len][00][base64(v)].
 *
 * Tecla:
 *   payload = 00 00 00 + str("KEY_...")
 *   pacote  = 00 00 00 + [len][00][payload]
 */
object LegacyProtocol {
    const val DEFAULT_PORT = 55000

    fun serializeString(value: String, raw: Boolean = false): ByteArray {
        val data = if (raw) value.toByteArray(Charsets.UTF_8) else b64(value)
        require(data.size <= 255) { "Campo excede 255 bytes: ${data.size}" }
        return byteArrayOf(data.size.toByte(), 0) + data
    }

    fun handshake(description: String, id: String, name: String): ByteArray {
        val payload = byteArrayOf(0x64, 0x00) +
            serializeString(description) +
            serializeString(id) +
            serializeString(name)
        return byteArrayOf(0x00, 0x00, 0x00) + serializeStringRaw(payload)
    }

    fun key(keyName: String): ByteArray {
        val payload = byteArrayOf(0x00, 0x00, 0x00) + serializeString(keyName)
        return byteArrayOf(0x00, 0x00, 0x00) + serializeStringRaw(payload)
    }

    fun key(key: RemoteKey): ByteArray = key(key.legacyKey)

    private fun serializeStringRaw(data: ByteArray): ByteArray {
        require(data.size <= 255) { "Payload excede 255 bytes: ${data.size}" }
        return byteArrayOf(data.size.toByte(), 0) + data
    }

    private fun b64(value: String): ByteArray =
        java.util.Base64.getEncoder().encode(value.toByteArray(Charsets.UTF_8))
}

/**
 * Parser puro de uma resposta completa do protocolo legado (sem I/O).
 * Formato: [3 bytes header][tvNameLen LE (2)][tvName][responseLen LE (2)][response]
 */
object LegacyResponseParser {

    fun parse(bytes: ByteArray, isHandshake: Boolean = true): LegacyResponse {
        if (bytes.size < 5) return LegacyResponse.Malformed("Resposta curta (${bytes.size} bytes)")
        val tvNameLen = (bytes[1].toInt() and 0xFF) or ((bytes[2].toInt() and 0xFF) shl 8)
        var offset = 3
        if (bytes.size < offset + tvNameLen + 2) {
            return LegacyResponse.Malformed("Resposta truncada no nome da TV")
        }
        val tvName = String(bytes, offset, tvNameLen, Charsets.UTF_8)
        offset += tvNameLen
        val responseLen = (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)
        offset += 2
        if (bytes.size < offset + responseLen || responseLen == 0) {
            return LegacyResponse.Malformed("Resposta truncada no corpo")
        }
        val response = bytes.copyOfRange(offset, offset + responseLen)
        val hex = response.joinToString("") { "%02x".format(it) }
        return when {
            response.contentEquals(byteArrayOf(0x64, 0x00, 0x01, 0x00)) ->
                LegacyResponse.AccessGranted(tvName)
            response.contentEquals(byteArrayOf(0x64, 0x00, 0x00, 0x00)) ->
                LegacyResponse.AccessDenied(tvName)
            response.contentEquals(byteArrayOf(0x00, 0x00, 0x00, 0x00)) ->
                LegacyResponse.ControlAccepted(tvName)
            response[0] == 0x65.toByte() ->
                LegacyResponse.AuthorizationCancelled(tvName)
            response[0] == 0x0A.toByte() ->
                LegacyResponse.AuthorizationPending(tvName)
            else -> LegacyResponse.Unknown(response[0].toInt() and 0xFF, tvName, hex)
        }
    }
}
