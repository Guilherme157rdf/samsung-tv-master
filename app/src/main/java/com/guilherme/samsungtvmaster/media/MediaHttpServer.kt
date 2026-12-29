package com.guilherme.samsungtvmaster.media

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import javax.inject.Inject

/**
 * Servidor HTTP mínimo para a TV buscar o arquivo de mídia do celular.
 * Suporta GET/HEAD e Range (bytes=inicio-fim), necessário para vídeos.
 */
class MediaHttpServer @Inject constructor() {

    data class RangeSpec(val start: Long, val end: Long)

    private var serverSocket: ServerSocket? = null
    private var scope: CoroutineScope? = null
    private var job: Job? = null
    @Volatile private var running = false

    val isRunning: Boolean get() = running

    @Synchronized
    fun start(port: Int, file: File): Result<String> {
        stop()
        if (!file.exists() || !file.isFile) return Result.failure(IllegalArgumentException("Arquivo de mídia não encontrado"))
        return try {
            val ss = ServerSocket()
            ss.reuseAddress = true
            ss.bind(InetSocketAddress(port))
            val localIp = localIpv4() ?: run {
                ss.close()
                return Result.failure(IllegalStateException("Celular sem IP local na rede (Wi-Fi desconectado?)"))
            }
            serverSocket = ss
            running = true
            val newScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            scope = newScope
            job = newScope.launch {
                while (isActive && running) {
                    val client = try {
                        ss.accept()
                    } catch (_: SocketTimeoutException) {
                        continue
                    } catch (_: Exception) {
                        break
                    }
                    newScope.launch { handleClient(client, file) }
                }
            }
            Result.success("http://$localIp:$port/${file.name}")
        } catch (e: Exception) {
            running = false
            runCatching { serverSocket?.close() }
            serverSocket = null
            Result.failure(e)
        }
    }

    @Synchronized
    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { job?.cancel() }
        runCatching { scope?.cancel() }
        job = null
        scope = null
    }

    private fun handleClient(client: Socket, file: File) {
        client.use { socket ->
            try {
                socket.soTimeout = 15_000
                val input = BufferedInputStream(socket.getInputStream())
                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                var rangeHeader: String? = null
                var contentFeaturesOk = false
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        val name = line.substring(0, idx).trim().lowercase()
                        val value = line.substring(idx + 1).trim()
                        if (name == "range") rangeHeader = value
                        if (name == "getcontentfeatures.dlna.org" && value == "1") contentFeaturesOk = true
                    }
                }
                if (method != "GET" && method != "HEAD") {
                    writeStatus(socket.getOutputStream(), 405, "Method Not Allowed", emptyList())
                    return
                }
                val total = file.length()
                val mime = mimeTypeFor(file.name)
                val out = socket.getOutputStream()
                val range = parseRange(rangeHeader, total)
                val baseHeaders = mutableListOf(
                    "Content-Type" to mime,
                    "Accept-Ranges" to "bytes",
                    "transferMode.dlna.org" to "Streaming",
                    "Connection" to "close"
                )
                if (contentFeaturesOk) {
                    baseHeaders += "contentFeatures.dlna.org" to "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"
                }
                if (rangeHeader != null && range == null) {
                    writeStatus(out, 416, "Range Not Satisfiable", baseHeaders + ("Content-Range" to "bytes */$total"))
                    return
                }
                val start: Long
                val end: Long
                val status: String
                if (range == null) {
                    start = 0
                    end = total - 1
                    status = "200 OK"
                } else {
                    start = range.start
                    end = range.end
                    status = "206 Partial Content"
                }
                val length = if (total == 0L) 0L else (end - start + 1)
                val headers = baseHeaders.toMutableList()
                if (range != null) headers += "Content-Range" to "bytes $start-$end/$total"
                headers += "Content-Length" to length.toString()
                val head = buildString {
                    append("HTTP/1.1 $status\r\n")
                    for ((k, v) in headers) append("$k: $v\r\n")
                    append("\r\n")
                }
                out.write(head.toByteArray(Charsets.US_ASCII))
                if (method == "GET" && length > 0) {
                    file.inputStream().use { stream ->
                        stream.skip(start)
                        copyRange(stream, out, length)
                    }
                }
                out.flush()
            } catch (_: Exception) {
                // Cliente (TV) fechou a conexão ou ocorreu timeout: apenas encerra.
            }
        }
    }

    private fun copyRange(input: InputStream, output: OutputStream, length: Long) {
        val buffer = ByteArray(64 * 1024)
        var remaining = length
        while (remaining > 0) {
            val toRead = minOf(buffer.size.toLong(), remaining).toInt()
            val read = input.read(buffer, 0, toRead)
            if (read < 0) break
            output.write(buffer, 0, read)
            remaining -= read
        }
    }

    private fun writeStatus(out: OutputStream, code: Int, text: String, headers: List<Pair<String, String>>) {
        val head = buildString {
            append("HTTP/1.1 $code $text\r\n")
            for ((k, v) in headers) append("$k: $v\r\n")
            append("Content-Length: 0\r\nConnection: close\r\n\r\n")
        }
        out.write(head.toByteArray(Charsets.US_ASCII))
        out.flush()
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            if (sb.length > 8192) return null
            sb.append(b.toChar())
        }
    }

    fun localIpv4(): String? {
        return runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { it.isSiteLocalAddress }
                ?.hostAddress
        }.getOrNull()
    }

    companion object {
        fun parseRange(header: String?, total: Long): RangeSpec? {
            if (header.isNullOrBlank()) return null
            val value = header.trim().removePrefix("bytes=")
            val first = value.split(",")[0].trim()
            val dash = first.indexOf('-')
            if (dash < 0) return null
            val startPart = first.substring(0, dash).trim()
            val endPart = first.substring(dash + 1).trim()
            if (total <= 0) return RangeSpec(0, 0)
            return try {
                if (startPart.isEmpty()) {
                    val suffix = endPart.toLongOrNull() ?: return null
                    if (suffix <= 0) return null
                    val start = (total - suffix).coerceAtLeast(0)
                    RangeSpec(start, total - 1)
                } else {
                    val start = startPart.toLongOrNull() ?: return null
                    if (start < 0 || start >= total) return null
                    val requestedEnd = if (endPart.isEmpty()) total - 1 else (endPart.toLongOrNull() ?: return null)
                    val end = requestedEnd.coerceAtMost(total - 1)
                    if (end < start) return null
                    RangeSpec(start, end)
                }
            } catch (_: Exception) {
                null
            }
        }

        fun mimeTypeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "mov" -> "video/quicktime"
            "mp3" -> "audio/mpeg"
            "m4a", "aac" -> "audio/mp4"
            "wav" -> "audio/wav"
            "ogg" -> "audio/ogg"
            "flac" -> "audio/flac"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            else -> "application/octet-stream"
        }

        fun isVideoMime(mime: String): Boolean = mime.startsWith("video/")
    }
}
