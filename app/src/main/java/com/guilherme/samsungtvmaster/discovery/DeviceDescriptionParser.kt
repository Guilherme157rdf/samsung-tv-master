package com.guilherme.samsungtvmaster.discovery

import com.guilherme.samsungtvmaster.core.TvDevice

data class DeviceDescription(
    val udn: String,
    val friendlyName: String,
    val modelName: String,
    val manufacturer: String,
    val deviceType: String,
    val mac: String?,
    val isRenderer: Boolean,
    val avTransportControlUrl: String?,
    val renderingControlUrl: String?
)

/**
 * Parser puro do XML de descrição UPnP (device description). Aceita tags com
 * prefixo de namespace (ex.: <sec:WiFiMac>).
 */
object DeviceDescriptionParser {

    private fun tag(xml: String, localName: String): String? {
        val regex = Regex(
            "<(?:[A-Za-z0-9_.-]+:)?$localName\\b[^>]*>(.*?)</(?:[A-Za-z0-9_.-]+:)?$localName>",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val raw = regex.find(xml)?.groupValues?.getOrNull(1) ?: return null
        val cleaned = raw.trim()
            .removePrefix("<![CDATA[").removeSuffix("]]>")
            .trim()
        return unescape(cleaned).ifBlank { null }
    }

    private fun unescape(value: String): String = value
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")

    fun parse(xml: String): DeviceDescription? {
        val udn = tag(xml, "UDN") ?: tag(xml, "udn") ?: ""
        val friendlyName = tag(xml, "friendlyName") ?: ""
        val modelName = tag(xml, "modelName") ?: ""
        val manufacturer = tag(xml, "manufacturer") ?: ""
        val deviceType = tag(xml, "deviceType") ?: ""
        val macRaw = tag(xml, "WiFiMac") ?: tag(xml, "wifiMac") ?: tag(xml, "MACAddress") ?: tag(xml, "macAddress")
        if (udn.isBlank() && friendlyName.isBlank() && modelName.isBlank()) return null

        val serviceBlocks = Regex("<(?:[A-Za-z0-9_.-]+:)?service\\b[^>]*>(.*?)</(?:[A-Za-z0-9_.-]+:)?service>", RegexOption.DOT_MATCHES_ALL)
            .findAll(xml).map { it.groupValues[1] }.toList()
        var avTransport: String? = null
        var rendering: String? = null
        for (block in serviceBlocks) {
            val type = tag(block, "serviceType") ?: continue
            val control = tag(block, "controlURL") ?: continue
            if (type.contains("AVTransport", ignoreCase = true) && avTransport == null) avTransport = control
            if (type.contains("RenderingControl", ignoreCase = true) && rendering == null) rendering = control
        }
        val isRenderer = deviceType.contains("MediaRenderer", ignoreCase = true) ||
            serviceBlocks.any { tag(it, "serviceType")?.contains("AVTransport", ignoreCase = true) == true }

        return DeviceDescription(
            udn = udn,
            friendlyName = friendlyName,
            modelName = modelName,
            manufacturer = manufacturer,
            deviceType = deviceType,
            mac = macRaw?.let { TvDevice.normalizeMac(it) },
            isRenderer = isRenderer,
            avTransportControlUrl = avTransport,
            renderingControlUrl = rendering
        )
    }

    fun resolveUrl(base: String, path: String?): String? {
        if (path.isNullOrBlank()) return null
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        return try {
            val baseUri = java.net.URI(base)
            val resolved = baseUri.resolve(path.trim())
            resolved.toString()
        } catch (_: Exception) {
            null
        }
    }
}
