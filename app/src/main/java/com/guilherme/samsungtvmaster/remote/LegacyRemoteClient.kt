package com.guilherme.samsungtvmaster.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket

sealed interface ConnectResult {
    data class Granted(val tvName: String) : ConnectResult
    data class Denied(val reason: String) : ConnectResult
    data class Failure(val reason: String) : ConnectResult
}

sealed interface KeySendResult {
    data class Accepted(val tvName: String) : KeySendResult
    data class Rejected(val reason: String, val connectionLost: Boolean = false) : KeySendResult
}

/**
 * Cliente do protocolo legado (TCP 55000). Mantém uma única conexão aberta e
 * serializa comandos; cada tecla aguarda a resposta de "control accepted".
 */
class LegacyRemoteClient {

    private var socket: Socket? = null
    private val mutex = Mutex()

    suspend fun connect(
        ip: String,
        port: Int = LegacyProtocol.DEFAULT_PORT,
        description: String,
        id: String = "",
        name: String,
        connectTimeoutMs: Int = 5_000,
        authorizeTimeoutMs: Int = 90_000,
        onAwaitingAuthorization: (String) -> Unit = {}
    ): ConnectResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeLocked()
            try {
                val s = Socket()
                s.connect(InetSocketAddress(ip, port), connectTimeoutMs)
                s.soTimeout = connectTimeoutMs + 3_000
                s.tcpNoDelay = true
                s.getOutputStream().write(LegacyProtocol.handshake(description, id, name))
                s.getOutputStream().flush()

                var pendingNotified = false
                val deadline = System.currentTimeMillis() + authorizeTimeoutMs
                while (true) {
                    val response = readResponse(s.getInputStream())
                        ?: return@withLock ConnectResult.Failure("Conexão encerrada pela TV durante o handshake")
                    when (response) {
                        is LegacyResponse.AccessGranted -> {
                            s.soTimeout = 5_000
                            socket = s
                            return@withLock ConnectResult.Granted(response.tvName)
                        }
                        is LegacyResponse.AccessDenied -> {
                            s.close()
                            return@withLock ConnectResult.Denied(
                                "A TV recusou a conexão. Verifique se ela está desbloqueada e se outro controle remoto não está em uso."
                            )
                        }
                        is LegacyResponse.AuthorizationCancelled -> {
                            s.close()
                            return@withLock ConnectResult.Denied(
                                "Autorização cancelada na TV. Aceite o pedido de acesso exibido na tela."
                            )
                        }
                        is LegacyResponse.AuthorizationPending -> {
                            if (!pendingNotified) {
                                pendingNotified = true
                                onAwaitingAuthorization(response.tvName)
                            }
                            if (System.currentTimeMillis() > deadline) {
                                s.close()
                                return@withLock ConnectResult.Failure(
                                    "Tempo esgotado aguardando você aceitar o pedido na TV (${response.tvName.ifBlank { ip }})."
                                )
                            }
                            // Enquanto aguarda autorização a TV pode demorar a responder.
                            s.soTimeout = 5_000
                        }
                        is LegacyResponse.Malformed -> {
                            s.close()
                            return@withLock ConnectResult.Failure("Resposta inválida da TV: ${response.detail}")
                        }
                        else -> {
                            // Respostas desconhecidas durante o handshake são registradas e ignoradas.
                        }
                    }
                }
                @Suppress("UNREACHABLE_CODE")
                ConnectResult.Failure("Handshake não concluído")
            } catch (e: Exception) {
                closeLocked()
                ConnectResult.Failure(friendlyError(e, ip, port))
            }
        }
    }

    suspend fun sendKey(keyName: String, keyIntervalMs: Long = 200): KeySendResult =
        withContext(Dispatchers.IO) {
            mutex.withLock<KeySendResult> {
                val s = socket ?: return@withLock KeySendResult.Rejected("Sem conexão com a TV")
                try {
                    s.getOutputStream().write(LegacyProtocol.key(keyName))
                    s.getOutputStream().flush()
                    val response = readResponse(s.getInputStream())
                    delay(keyIntervalMs)
                    when (response) {
                        is LegacyResponse.ControlAccepted -> KeySendResult.Accepted(response.tvName)
                        is LegacyResponse.AccessGranted -> KeySendResult.Accepted(response.tvName)
                        is LegacyResponse.AccessDenied -> {
                            closeLocked()
                            KeySendResult.Rejected("A TV recusou o comando (acesso revogado?)", connectionLost = true)
                        }
                        is LegacyResponse.AuthorizationCancelled -> {
                            closeLocked()
                            KeySendResult.Rejected("Sessão cancelada na TV", connectionLost = true)
                        }
                        null -> {
                            closeLocked()
                            KeySendResult.Rejected("A TV encerrou a conexão", connectionLost = true)
                        }
                        is LegacyResponse.Unknown -> {
                            closeLocked()
                            KeySendResult.Rejected(
                                "Resposta inesperada da TV (código 0x%02x): $keyName".format(response.code),
                                connectionLost = true
                            )
                        }
                        is LegacyResponse.Malformed -> {
                            closeLocked()
                            KeySendResult.Rejected("Resposta inválida: ${response.detail}", connectionLost = true)
                        }
                        is LegacyResponse.AuthorizationPending -> {
                            KeySendResult.Rejected("A TV pediu autorização novamente; reconecte e aceite na tela.")
                        }
                    }
                } catch (e: Exception) {
                    closeLocked()
                    KeySendResult.Rejected(friendlyError(e, "", 0), connectionLost = true)
                }
            }
        }

    suspend fun disconnect() {
        mutex.withLock { closeLocked() }
    }

    fun isConnected(): Boolean = socket?.let { it.isConnected && !it.isClosed } == true

    fun closeNow() = closeLocked()

    private fun closeLocked() {
        try {
            socket?.close()
        } catch (_: Exception) {
        }
        socket = null
    }

    private fun readResponse(input: InputStream): LegacyResponse? {
        val header = readFully(input, 3) ?: return null
        val tvNameLen = (header[1].toInt() and 0xFF) or ((header[2].toInt() and 0xFF) shl 8)
        val tvName = if (tvNameLen > 0) readFully(input, tvNameLen) ?: ByteArray(0) else ByteArray(0)
        val lenBytes = readFully(input, 2) ?: return null
        val responseLen = (lenBytes[0].toInt() and 0xFF) or ((lenBytes[1].toInt() and 0xFF) shl 8)
        if (responseLen == 0 || responseLen > 4096) {
            val combined = header + tvName + byteArrayOf(responseLen.toByte(), (responseLen shr 8).toByte())
            return LegacyResponseParser.parse(combined)
        }
        val response = readFully(input, responseLen) ?: return null
        val combined = header + tvName + lenBytes + response
        return LegacyResponseParser.parse(combined)
    }

    private fun readFully(input: InputStream, count: Int): ByteArray? {
        val buffer = ByteArray(count)
        var read = 0
        while (read < count) {
            val n = input.read(buffer, read, count - read)
            if (n < 0) return if (read == 0) null else buffer.copyOf(read)
            read += n
        }
        return buffer
    }

    private fun friendlyError(e: Exception, ip: String, port: Int): String = when (e) {
        is java.net.SocketTimeoutException ->
            "Tempo esgotado falando com $ip:${port.ifZero(LegacyProtocol.DEFAULT_PORT)}. Aceite o pedido na TV ou verifique se o IP está correto."
        is java.net.ConnectException ->
            "Conexão recusada em $ip:${port.ifZero(LegacyProtocol.DEFAULT_PORT)}. A TV está ligada e na mesma rede? O controle remoto remoto está habilitado?"
        is java.net.NoRouteToHostException ->
            "Sem rota para $ip. Verifique se o celular e a TV estão na mesma rede Wi-Fi."
        is java.net.UnknownHostException ->
            "Endereço inválido: $ip."
        is IOException -> "Falha de rede: ${e.message ?: e.javaClass.simpleName}"
        else -> "Erro inesperado: ${e.message ?: e.javaClass.simpleName}"
    }

    private fun Int.ifZero(fallback: Int): Int = if (this == 0) fallback else this
}
