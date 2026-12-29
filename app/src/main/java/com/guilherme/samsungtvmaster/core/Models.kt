package com.guilherme.samsungtvmaster.core

enum class DeviceSource(val label: String) {
    SSDP("SSDP/UPnP"),
    MANUAL("Manual"),
    SCAN("Varredura TCP")
}

data class TvDevice(
    val udn: String,
    val name: String,
    val model: String,
    val manufacturer: String,
    val ip: String,
    val mac: String? = null,
    val location: String? = null,
    val source: DeviceSource = DeviceSource.SSDP,
    val lastSeen: Long = System.currentTimeMillis(),
    val isRenderer: Boolean = false,
    val avTransportControlUrl: String? = null,
    val renderingControlUrl: String? = null
) {
    val displayModel: String
        get() = if (model.isBlank()) "Modelo não informado" else model

    val displayName: String
        get() = if (name.isBlank()) "TV em $ip" else name

    companion object {
        fun manual(ip: String, name: String = "", mac: String? = null): TvDevice = TvDevice(
            udn = "manual:$ip",
            name = name.ifBlank { "TV manual" },
            model = "",
            manufacturer = "",
            ip = ip,
            mac = mac?.let(::normalizeMac),
            source = DeviceSource.MANUAL
        )

        fun normalizeMac(raw: String): String? {
            val hex = raw.replace(Regex("[^0-9A-Fa-f]"), "").uppercase()
            if (hex.length != 12) return null
            return hex.chunked(2).joinToString(":")
        }
    }
}

data class DiscoveryResult(
    val devices: List<TvDevice>,
    val messages: List<String>,
    val durationMs: Long
)

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data class Connected(val tvName: String?) : ConnectionState
    data class AwaitingAuthorization(val tvName: String?) : ConnectionState
    data class Failed(val reason: String) : ConnectionState
}

enum class SupportLevel(val label: String, val short: String) {
    CONFIRMADO("Confirmado no modelo", "CONFIRMADO"),
    PROVAVEL("Provável (protocolo documentado, falta teste na TV)", "PROVÁVEL"),
    EXPERIMENTAL("Experimental", "EXPERIMENTAL"),
    INCONCLUSIVO("Inconclusivo (falta evidência)", "INCONCLUSIVO"),
    INCOMPATIVEL("Incompatível com esta geração", "INCOMPATÍVEL")
}

data class Capability(
    val id: String,
    val title: String,
    val level: SupportLevel,
    val summary: String,
    val evidence: String,
    val nextStep: String
)

data class CommandLogEntry(
    val id: Long,
    val keyLabel: String,
    val legacyKey: String,
    val timestamp: Long,
    val ok: Boolean,
    val result: String
)

data class AppSettings(
    val remoteName: String = "TV Master",
    val remoteDescription: String = "Android Remote",
    val haptics: Boolean = true,
    val autoReconnect: Boolean = true,
    val dmrControlTemplate: String = "http://%s:9197/dmr/control/",
    val mediaPort: Int = 8765
)

enum class CheckStatus(val label: String) {
    OK("OK"),
    FALHOU("FALHOU"),
    INCONCLUSIVO("INCONCLUSIVO"),
    NAO_EXECUTADO("NÃO EXECUTADO")
}

data class DiagnosticCheck(
    val name: String,
    val target: String,
    val status: CheckStatus,
    val detail: String
)

data class DiagnosticReport(
    val id: Long,
    val timestamp: Long,
    val ip: String,
    val checks: List<DiagnosticCheck>,
    val tvName: String? = null,
    val model: String? = null,
    val mac: String? = null
) {
    val legacyPortOpen: Boolean
        get() = checks.any { it.name == "TCP 55000 (controle legado)" && it.status == CheckStatus.OK }
    val tizenPortOpen: Boolean
        get() = checks.any { it.name.startsWith("TCP 8001") && it.status == CheckStatus.OK }
}

data class MediaStatus(
    val fileName: String? = null,
    val fileSize: Long = 0L,
    val serverRunning: Boolean = false,
    val serverUrl: String? = null,
    val serverError: String? = null,
    val dlnaTarget: String? = null,
    val transportState: String? = null,
    val volume: Int? = null,
    val muted: Boolean? = null,
    val message: String? = null,
    val busy: Boolean = false
)
