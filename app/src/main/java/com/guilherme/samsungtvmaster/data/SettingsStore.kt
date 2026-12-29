package com.guilherme.samsungtvmaster.data

import android.content.Context
import android.content.SharedPreferences
import com.guilherme.samsungtvmaster.core.AppSettings
import com.guilherme.samsungtvmaster.core.CheckStatus
import com.guilherme.samsungtvmaster.core.CommandLogEntry
import com.guilherme.samsungtvmaster.core.DeviceSource
import com.guilherme.samsungtvmaster.core.DiagnosticCheck
import com.guilherme.samsungtvmaster.core.DiagnosticReport
import com.guilherme.samsungtvmaster.core.TvDevice
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsStore @Inject constructor(@ApplicationContext context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("tv_master", Context.MODE_PRIVATE)

    fun loadDevices(): List<TvDevice> = runCatching {
        val array = JSONArray(prefs.getString(KEY_DEVICES, "[]"))
        (0 until array.length()).mapNotNull { i ->
            val o = array.getJSONObject(i)
            val udn = o.optString("udn")
            val ip = o.optString("ip")
            if (ip.isBlank()) null else TvDevice(
                udn = udn.ifBlank { "manual:$ip" },
                name = o.optString("name"),
                model = o.optString("model"),
                manufacturer = o.optString("manufacturer"),
                ip = ip,
                mac = o.optString("mac").ifBlank { null },
                location = o.optString("location").ifBlank { null },
                source = runCatching { DeviceSource.valueOf(o.optString("source", "SSDP")) }.getOrDefault(DeviceSource.SSDP),
                lastSeen = o.optLong("lastSeen", System.currentTimeMillis()),
                isRenderer = o.optBoolean("isRenderer", false),
                avTransportControlUrl = o.optString("av").ifBlank { null },
                renderingControlUrl = o.optString("rc").ifBlank { null }
            )
        }
    }.getOrDefault(emptyList())

    fun saveDevices(devices: List<TvDevice>) {
        val array = JSONArray()
        for (d in devices) {
            array.put(JSONObject().apply {
                put("udn", d.udn)
                put("name", d.name)
                put("model", d.model)
                put("manufacturer", d.manufacturer)
                put("ip", d.ip)
                put("mac", d.mac ?: "")
                put("location", d.location ?: "")
                put("source", d.source.name)
                put("lastSeen", d.lastSeen)
                put("isRenderer", d.isRenderer)
                put("av", d.avTransportControlUrl ?: "")
                put("rc", d.renderingControlUrl ?: "")
            })
        }
        prefs.edit().putString(KEY_DEVICES, array.toString()).apply()
    }

    fun loadSelectedUdn(): String? = prefs.getString(KEY_SELECTED_UDN, null)

    fun saveSelectedUdn(udn: String?) {
        prefs.edit().apply {
            if (udn == null) remove(KEY_SELECTED_UDN) else putString(KEY_SELECTED_UDN, udn)
        }.apply()
    }

    fun loadHistory(): List<CommandLogEntry> = runCatching {
        val array = JSONArray(prefs.getString(KEY_HISTORY, "[]"))
        (0 until array.length()).mapNotNull { i ->
            val o = array.getJSONObject(i)
            CommandLogEntry(
                id = o.optLong("id"),
                keyLabel = o.optString("keyLabel"),
                legacyKey = o.optString("legacyKey"),
                timestamp = o.optLong("timestamp"),
                ok = o.optBoolean("ok"),
                result = o.optString("result")
            )
        }
    }.getOrDefault(emptyList())

    fun saveHistory(history: List<CommandLogEntry>) {
        val array = JSONArray()
        history.take(MAX_HISTORY).forEach { h ->
            array.put(JSONObject().apply {
                put("id", h.id)
                put("keyLabel", h.keyLabel)
                put("legacyKey", h.legacyKey)
                put("timestamp", h.timestamp)
                put("ok", h.ok)
                put("result", h.result)
            })
        }
        prefs.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    fun clearHistory() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    fun loadSettings(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            remoteName = prefs.getString(KEY_REMOTE_NAME, defaults.remoteName) ?: defaults.remoteName,
            remoteDescription = prefs.getString(KEY_REMOTE_DESC, defaults.remoteDescription) ?: defaults.remoteDescription,
            haptics = prefs.getBoolean(KEY_HAPTICS, defaults.haptics),
            autoReconnect = prefs.getBoolean(KEY_AUTORECONNECT, defaults.autoReconnect),
            dmrControlTemplate = prefs.getString(KEY_DMR_TEMPLATE, defaults.dmrControlTemplate) ?: defaults.dmrControlTemplate,
            mediaPort = prefs.getInt(KEY_MEDIA_PORT, defaults.mediaPort).coerceIn(1024, 65535)
        )
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_REMOTE_NAME, settings.remoteName)
            .putString(KEY_REMOTE_DESC, settings.remoteDescription)
            .putBoolean(KEY_HAPTICS, settings.haptics)
            .putBoolean(KEY_AUTORECONNECT, settings.autoReconnect)
            .putString(KEY_DMR_TEMPLATE, settings.dmrControlTemplate)
            .putInt(KEY_MEDIA_PORT, settings.mediaPort)
            .apply()
    }

    fun loadReport(): DiagnosticReport? = runCatching {
        val raw = prefs.getString(KEY_REPORT, null) ?: return null
        val o = JSONObject(raw)
        val checksArray = o.optJSONArray("checks") ?: JSONArray()
        val checks = (0 until checksArray.length()).map { i ->
            val c = checksArray.getJSONObject(i)
            DiagnosticCheck(
                name = c.optString("name"),
                target = c.optString("target"),
                status = runCatching { CheckStatus.valueOf(c.optString("status")) }.getOrDefault(CheckStatus.NAO_EXECUTADO),
                detail = c.optString("detail")
            )
        }
        DiagnosticReport(
            id = o.optLong("id"),
            timestamp = o.optLong("timestamp"),
            ip = o.optString("ip"),
            checks = checks,
            tvName = o.optString("tvName").ifBlank { null },
            model = o.optString("model").ifBlank { null },
            mac = o.optString("mac").ifBlank { null }
        )
    }.getOrNull()

    fun saveReport(report: DiagnosticReport) {
        val checks = JSONArray()
        report.checks.forEach { c ->
            checks.put(JSONObject().apply {
                put("name", c.name)
                put("target", c.target)
                put("status", c.status.name)
                put("detail", c.detail)
            })
        }
        val json = JSONObject().apply {
            put("id", report.id)
            put("timestamp", report.timestamp)
            put("ip", report.ip)
            put("tvName", report.tvName ?: "")
            put("model", report.model ?: "")
            put("mac", report.mac ?: "")
            put("checks", checks)
        }
        prefs.edit().putString(KEY_REPORT, json.toString()).apply()
    }

    fun clearReport() {
        prefs.edit().remove(KEY_REPORT).apply()
    }

    companion object {
        const val MAX_HISTORY = 80
        private const val KEY_DEVICES = "devices"
        private const val KEY_SELECTED_UDN = "selected_udn"
        private const val KEY_HISTORY = "history"
        private const val KEY_REPORT = "last_report"
        private const val KEY_REMOTE_NAME = "remote_name"
        private const val KEY_REMOTE_DESC = "remote_desc"
        private const val KEY_HAPTICS = "haptics"
        private const val KEY_AUTORECONNECT = "auto_reconnect"
        private const val KEY_DMR_TEMPLATE = "dmr_template"
        private const val KEY_MEDIA_PORT = "media_port"
    }
}
