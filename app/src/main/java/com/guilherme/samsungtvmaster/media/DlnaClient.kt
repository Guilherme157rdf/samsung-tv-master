package com.guilherme.samsungtvmaster.media

import com.guilherme.samsungtvmaster.core.TvDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import javax.inject.Inject

/**
 * Cliente DLNA/UPnP AV para o renderer digital (DMR) da TV.
 * Serviços usados: AVTransport:1 e RenderingControl:1 via SOAP 1.1.
 */
class DlnaClient @Inject constructor(private val okHttp: OkHttpClient) {

    data class Endpoints(val avTransport: String, val renderingControl: String)

    companion object {
        const val AV_TRANSPORT = "urn:schemas-upnp-org:service:AVTransport:1"
        const val RENDERING_CONTROL = "urn:schemas-upnp-org:service:RenderingControl:1"

        fun escapeXml(value: String): String = buildString {
            for (c in value) {
                when (c) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&apos;")
                    else -> append(c)
                }
            }
        }

        fun buildEnvelope(serviceType: String, action: String, args: List<Pair<String, String>>): String = buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>")
            append("<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">")
            append("<s:Body>")
            append("<u:$action xmlns:u=\"$serviceType\">")
            for ((name, value) in args) {
                append("<$name>${escapeXml(value)}</$name>")
            }
            append("</u:$action>")
            append("</s:Body></s:Envelope>")
        }

        fun buildDidlMetadata(title: String, url: String, mime: String, isVideo: Boolean): String {
            val upnpClass = if (isVideo) "object.item.videoItem" else "object.item.audioItem.musicTrack"
            return "&lt;DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" " +
                "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
                "xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\"&gt;" +
                "&lt;item id=\"0\" parentID=\"-1\" restricted=\"1\"&gt;" +
                "&lt;dc:title&gt;${escapeXml(title)}&lt;/dc:title&gt;" +
                "&lt;upnp:class&gt;$upnpClass&lt;/upnp:class&gt;" +
                "&lt;res protocolInfo=\"http-get:*:$mime:DLNA.ORG_OP=01;DLNA.ORG_CI=0\"&gt;${escapeXml(url)}&lt;/res&gt;" +
                "&lt;/item&gt;&lt;/DIDL-Lite&gt;"
        }

        fun endpointsFor(device: TvDevice, template: String): Endpoints {
            val base = template.replace("%s", device.ip).trimEnd('/')
            val av = device.avTransportControlUrl ?: "$base/AVTransport"
            val rc = device.renderingControlUrl ?: "$base/RenderingControl"
            return Endpoints(av, rc)
        }

        fun extractTag(xml: String, tag: String): String? {
            val regex = Regex("<(?:[A-Za-z0-9_.-]+:)?$tag\\b[^>]*>(.*?)</(?:[A-Za-z0-9_.-]+:)?$tag>", RegexOption.DOT_MATCHES_ALL)
            return regex.find(xml)?.groupValues?.getOrNull(1)?.trim()
        }

        fun parseClock(value: String?): Int? {
            if (value.isNullOrBlank()) return null
            val parts = value.trim().split(":")
            if (parts.size != 3) return null
            val h = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            val sParts = parts[2].split(".")
            val s = sParts[0].toIntOrNull() ?: return null
            return h * 3600 + m * 60 + s
        }

        fun formatClock(totalSeconds: Int): String {
            val safe = totalSeconds.coerceAtLeast(0)
            return "%02d:%02d:%02d".format(safe / 3600, (safe % 3600) / 60, safe % 60)
        }
    }

    suspend fun setAvTransportUri(
        device: TvDevice,
        template: String,
        url: String,
        title: String,
        mime: String,
        isVideo: Boolean
    ): Result<Unit> {
        val ep = endpointsFor(device, template)
        return call(
            ep.avTransport, AV_TRANSPORT, "SetAVTransportURI", listOf(
                "InstanceID" to "0",
                "CurrentURI" to url,
                "CurrentURIMetaData" to buildDidlMetadata(title, url, mime, isVideo)
            )
        ).map { }
    }

    suspend fun play(device: TvDevice, template: String): Result<Unit> =
        avCall(device, template, "Play", listOf("InstanceID" to "0", "Speed" to "1"))

    suspend fun pause(device: TvDevice, template: String): Result<Unit> =
        avCall(device, template, "Pause", listOf("InstanceID" to "0"))

    suspend fun stop(device: TvDevice, template: String): Result<Unit> =
        avCall(device, template, "Stop", listOf("InstanceID" to "0"))

    suspend fun seek(device: TvDevice, template: String, seconds: Int): Result<Unit> =
        avCall(
            device, template, "Seek",
            listOf("InstanceID" to "0", "Unit" to "REL_TIME", "Target" to formatClock(seconds))
        )

    suspend fun getTransportState(device: TvDevice, template: String): Result<String> {
        val ep = endpointsFor(device, template)
        return call(ep.avTransport, AV_TRANSPORT, "GetTransportInfo", listOf("InstanceID" to "0"))
            .map { extractTag(it, "CurrentTransportState") ?: "DESCONHECIDO" }
    }

    suspend fun getPositionSeconds(device: TvDevice, template: String): Result<Int> {
        val ep = endpointsFor(device, template)
        return call(ep.avTransport, AV_TRANSPORT, "GetPositionInfo", listOf("InstanceID" to "0"))
            .mapCatching { parseClock(extractTag(it, "RelTime")) ?: 0 }
    }

    suspend fun getVolume(device: TvDevice, template: String): Result<Int> {
        val ep = endpointsFor(device, template)
        return call(ep.renderingControl, RENDERING_CONTROL, "GetVolume", listOf("InstanceID" to "0", "Channel" to "Master"))
            .mapCatching { extractTag(it, "CurrentVolume")?.toIntOrNull() ?: error("Volume ausente na resposta") }
    }

    suspend fun setVolume(device: TvDevice, template: String, volume: Int): Result<Unit> {
        val ep = endpointsFor(device, template)
        val clamped = volume.coerceIn(0, 100)
        return call(
            ep.renderingControl, RENDERING_CONTROL, "SetVolume",
            listOf("InstanceID" to "0", "Channel" to "Master", "DesiredVolume" to clamped.toString())
        ).map { }
    }

    suspend fun setMute(device: TvDevice, template: String, muted: Boolean): Result<Unit> {
        val ep = endpointsFor(device, template)
        return call(
            ep.renderingControl, RENDERING_CONTROL, "SetMute",
            listOf("InstanceID" to "0", "Channel" to "Master", "DesiredMute" to if (muted) "1" else "0")
        ).map { }
    }

    private suspend fun avCall(device: TvDevice, template: String, action: String, args: List<Pair<String, String>>): Result<Unit> {
        val ep = endpointsFor(device, template)
        return call(ep.avTransport, AV_TRANSPORT, action, args).map { }
    }

    private suspend fun call(url: String, serviceType: String, action: String, args: List<Pair<String, String>>): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val envelope = buildEnvelope(serviceType, action, args)
                val request = Request.Builder()
                    .url(url)
                    .header("SOAPACTION", "\"$serviceType#$action\"")
                    .header("Content-Type", "text/xml; charset=\"utf-8\"")
                    .header("Connection", "close")
                    .post(envelope.toRequestBody("text/xml; charset=utf-8".toMediaType()))
                    .build()
                okHttp.newCall(request).execute().use { response ->
                    val text = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val fault = extractTag(text, "faultstring") ?: extractTag(text, "errorCode") ?: "HTTP ${response.code}"
                        throw IOException("$action falhou: $fault")
                    }
                    text
                }
            }
        }
}
