package com.guilherme.samsungtvmaster.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guilherme.samsungtvmaster.core.AppSettings
import com.guilherme.samsungtvmaster.core.CommandLogEntry
import com.guilherme.samsungtvmaster.core.ConnectionState
import com.guilherme.samsungtvmaster.core.DeviceSource
import com.guilherme.samsungtvmaster.core.DiagnosticReport
import com.guilherme.samsungtvmaster.core.MediaStatus
import com.guilherme.samsungtvmaster.core.RemoteKey
import com.guilherme.samsungtvmaster.core.TvDevice
import com.guilherme.samsungtvmaster.data.SettingsStore
import com.guilherme.samsungtvmaster.diag.Diagnostics
import com.guilherme.samsungtvmaster.discovery.SsdpDiscovery
import com.guilherme.samsungtvmaster.media.DlnaClient
import com.guilherme.samsungtvmaster.media.MediaHttpServer
import com.guilherme.samsungtvmaster.remote.ConnectResult
import com.guilherme.samsungtvmaster.remote.KeySendResult
import com.guilherme.samsungtvmaster.remote.LegacyRemoteClient
import com.guilherme.samsungtvmaster.remote.WakeOnLan
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class ToastMessage(val id: Long, val text: String)

data class UiState(
    val devices: List<TvDevice> = emptyList(),
    val selected: TvDevice? = null,
    val connection: ConnectionState = ConnectionState.Disconnected,
    val settings: AppSettings = AppSettings(),
    val history: List<CommandLogEntry> = emptyList(),
    val discovering: Boolean = false,
    val discoveryMessages: List<String> = emptyList(),
    val report: DiagnosticReport? = null,
    val runningDiagnostics: Boolean = false,
    val diagProgress: String? = null,
    val media: MediaStatus = MediaStatus(),
    val toast: ToastMessage? = null
)

@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: SettingsStore,
    private val ssdp: SsdpDiscovery,
    private val diagnostics: Diagnostics,
    private val dlna: DlnaClient,
    private val mediaServer: MediaHttpServer
) : ViewModel() {

    private val client = LegacyRemoteClient()
    private val connectMutex = Mutex()
    private var pendingMediaFile: File? = null

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        val devices = store.loadDevices()
        val selectedUdn = store.loadSelectedUdn()
        val selected = devices.firstOrNull { it.udn == selectedUdn } ?: devices.firstOrNull()
        val settings = store.loadSettings()
        _state.value = UiState(
            devices = devices,
            selected = selected,
            settings = settings,
            history = store.loadHistory(),
            report = store.loadReport()
        )
        if (selected != null && settings.autoReconnect) {
            connect(selected)
        }
    }

    private fun toast(text: String) {
        _state.update { it.copy(toast = ToastMessage(System.nanoTime(), text)) }
    }

    fun consumeToast(id: Long) {
        _state.update { if (it.toast?.id == id) it.copy(toast = null) else it }
    }

    fun updateSettings(settings: AppSettings) {
        val sanitized = settings.copy(
            remoteName = settings.remoteName.trim().ifBlank { "TV Master" },
            remoteDescription = settings.remoteDescription.trim().ifBlank { "Android Remote" },
            dmrControlTemplate = settings.dmrControlTemplate.trim().ifBlank { AppSettings().dmrControlTemplate },
            mediaPort = settings.mediaPort.coerceIn(1024, 65535)
        )
        store.saveSettings(sanitized)
        _state.update { it.copy(settings = sanitized) }
        toast("Configurações salvas")
    }

    fun discover() {
        if (_state.value.discovering) return
        viewModelScope.launch {
            _state.update { it.copy(discovering = true, discoveryMessages = emptyList()) }
            val result = ssdp.discover(timeoutMs = 4_500)
            val merged = mergeDevices(_state.value.devices, result.devices)
            store.saveDevices(merged)
            val selected = _state.value.selected?.let { sel -> merged.firstOrNull { it.udn == sel.udn } ?: sel }
            if (selected != null) store.saveSelectedUdn(selected.udn)
            val messages = buildList {
                addAll(result.messages)
                if (result.devices.isNotEmpty()) {
                    add("${result.devices.size} dispositivo(s) encontrado(s) em ${result.durationMs} ms.")
                } else {
                    add("Nada encontrado em ${result.durationMs} ms. Cadastre o IP da TV manualmente ou rode o Diagnóstico.")
                }
            }
            _state.update {
                it.copy(
                    discovering = false,
                    devices = merged,
                    selected = selected,
                    discoveryMessages = messages
                )
            }
        }
    }

    private fun mergeDevices(saved: List<TvDevice>, found: List<TvDevice>): List<TvDevice> {
        val result = saved.toMutableList()
        for (device in found) {
            val idx = result.indexOfFirst { it.udn == device.udn && !it.udn.startsWith("manual:") }
            if (idx >= 0) {
                val old = result[idx]
                result[idx] = device.copy(
                    mac = device.mac ?: old.mac,
                    avTransportControlUrl = device.avTransportControlUrl ?: old.avTransportControlUrl,
                    renderingControlUrl = device.renderingControlUrl ?: old.renderingControlUrl,
                    lastSeen = System.currentTimeMillis()
                )
            } else {
                val sameIpIdx = result.indexOfFirst { it.ip == device.ip && it.source == DeviceSource.MANUAL }
                if (sameIpIdx >= 0 && device.source == DeviceSource.SCAN) {
                    val old = result[sameIpIdx]
                    result[sameIpIdx] = old.copy(
                        name = if (device.name.startsWith("TV candidata")) old.name else device.name.ifBlank { old.name },
                        model = device.model.ifBlank { old.model },
                        manufacturer = device.manufacturer.ifBlank { old.manufacturer },
                        mac = device.mac ?: old.mac,
                        location = device.location ?: old.location,
                        isRenderer = device.isRenderer || old.isRenderer,
                        avTransportControlUrl = device.avTransportControlUrl ?: old.avTransportControlUrl,
                        renderingControlUrl = device.renderingControlUrl ?: old.renderingControlUrl,
                        lastSeen = System.currentTimeMillis()
                    )
                } else if (result.none { it.udn == device.udn }) {
                    result.add(device)
                }
            }
        }
        return result.sortedWith(compareBy({ it.source.ordinal }, { !it.isRenderer }, { it.displayName }))
    }

    fun addManualDevice(ipInput: String, name: String, macInput: String) {
        val ip = ipInput.trim()
        if (!isValidIpv4(ip)) {
            toast("IP inválido. Use o formato 192.168.0.10")
            return
        }
        val macNormalized = if (macInput.isBlank()) null else TvDevice.normalizeMac(macInput)
        if (macInput.isNotBlank() && macNormalized == null) {
            toast("MAC inválido. Use 12 dígitos hexadecimais (ex.: AA:BB:CC:DD:EE:FF)")
            return
        }
        val current = _state.value
        val existingSameIp = current.devices.firstOrNull { it.ip == ip }
        val device = existingSameIp?.copy(
            name = name.trim().ifBlank { existingSameIp.name },
            mac = macNormalized ?: existingSameIp.mac,
            lastSeen = System.currentTimeMillis()
        ) ?: TvDevice.manual(ip, name, macNormalized)
        val updated = current.devices.filterNot { it.udn == device.udn } + device
        store.saveDevices(updated)
        val selected = current.selected ?: device
        store.saveSelectedUdn(selected.udn)
        _state.update { it.copy(devices = updated, selected = selected) }
        toast(if (existingSameIp != null) "Dispositivo atualizado" else "TV adicionada: ${device.ip}")
    }

    private fun isValidIpv4(ip: String): Boolean {
        val parts = ip.split(".")
        if (parts.size != 4) return false
        return parts.all { p -> p.isNotEmpty() && p.length <= 3 && p.all { it.isDigit() } && (p.toIntOrNull() ?: 256) in 0..255 }
    }

    fun selectDevice(device: TvDevice) {
        val current = _state.value
        if (current.selected?.udn == device.udn && current.connection is ConnectionState.Connected) return
        store.saveSelectedUdn(device.udn)
        _state.update { it.copy(selected = device, connection = ConnectionState.Disconnected, media = it.media.copy(dlnaTarget = null, transportState = null)) }
        viewModelScope.launch {
            client.disconnect()
            connect(device)
        }
    }

    fun connect(device: TvDevice? = _state.value.selected) {
        if (device == null) {
            toast("Nenhuma TV selecionada")
            return
        }
        viewModelScope.launch {
            connectMutex.withLock {
                if (_state.value.connection is ConnectionState.Connecting) return@withLock
                val settings = _state.value.settings
                _state.update { it.copy(connection = ConnectionState.Connecting) }
                val result = client.connect(
                    ip = device.ip,
                    description = settings.remoteDescription,
                    name = settings.remoteName,
                    onAwaitingAuthorization = { tvName ->
                        _state.update { it.copy(connection = ConnectionState.AwaitingAuthorization(tvName)) }
                    }
                )
                when (result) {
                    is ConnectResult.Granted -> {
                        _state.update { it.copy(connection = ConnectionState.Connected(result.tvName.ifBlank { null })) }
                        touchDevice(device.udn)
                        toast("Conectado a ${result.tvName.ifBlank { device.displayName }}")
                    }
                    is ConnectResult.Denied -> {
                        _state.update { it.copy(connection = ConnectionState.Failed(result.reason)) }
                        toast(result.reason)
                    }
                    is ConnectResult.Failure -> {
                        _state.update { it.copy(connection = ConnectionState.Failed(result.reason)) }
                        toast(result.reason)
                    }
                }
            }
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            client.disconnect()
            _state.update { it.copy(connection = ConnectionState.Disconnected) }
            toast("Desconectado")
        }
    }

    fun sendKey(key: RemoteKey) {
        if (_state.value.connection !is ConnectionState.Connected) {
            toast("Conecte-se à TV antes de enviar comandos")
            return
        }
        viewModelScope.launch {
            val result = client.sendKey(key.legacyKey)
            val ok = result is KeySendResult.Accepted
            val resultText = when (result) {
                is KeySendResult.Accepted -> "Aceito pela TV"
                is KeySendResult.Rejected -> result.reason
            }
            appendHistory(key, ok, resultText)
            if (result is KeySendResult.Rejected) {
                if (result.connectionLost) {
                    _state.update { it.copy(connection = ConnectionState.Failed(result.reason)) }
                }
                toast("${key.label}: ${result.reason}")
            }
        }
    }

    private fun appendHistory(key: RemoteKey, ok: Boolean, result: String) {
        val entry = CommandLogEntry(
            id = System.nanoTime(),
            keyLabel = key.label,
            legacyKey = key.legacyKey,
            timestamp = System.currentTimeMillis(),
            ok = ok,
            result = result
        )
        val updated = (listOf(entry) + _state.value.history).take(SettingsStore.MAX_HISTORY)
        store.saveHistory(updated)
        _state.update { it.copy(history = updated) }
    }

    fun clearHistory() {
        store.clearHistory()
        _state.update { it.copy(history = emptyList()) }
        toast("Histórico limpo")
    }

    fun wakeOnLan() {
        val device = _state.value.selected ?: return toast("Nenhuma TV selecionada")
        val mac = device.mac ?: return toast("Cadastre o MAC da TV em Dispositivos para usar Wake-on-LAN")
        viewModelScope.launch {
            val result = WakeOnLan.wake(mac, device.ip)
            result.onSuccess { toast("Magic packet enviado para $mac (experimental: depende do suporte da TV)") }
                .onFailure { toast("WOL falhou: ${it.message ?: it.javaClass.simpleName}") }
        }
    }

    fun removeDevice(device: TvDevice) {
        viewModelScope.launch {
            if (_state.value.selected?.udn == device.udn) {
                client.disconnect()
            }
            val updated = _state.value.devices.filterNot { it.udn == device.udn }
            store.saveDevices(updated)
            val newSelected = if (_state.value.selected?.udn == device.udn) null else _state.value.selected
            store.saveSelectedUdn(newSelected?.udn)
            _state.update {
                it.copy(
                    devices = updated,
                    selected = newSelected,
                    connection = if (newSelected == null) ConnectionState.Disconnected else it.connection
                )
            }
            toast("Dispositivo removido")
        }
    }

    fun clearDevices() {
        viewModelScope.launch {
            client.disconnect()
            store.saveDevices(emptyList())
            store.saveSelectedUdn(null)
            _state.update {
                it.copy(
                    devices = emptyList(),
                    selected = null,
                    connection = ConnectionState.Disconnected,
                    media = it.media.copy(dlnaTarget = null, transportState = null)
                )
            }
            toast("TVs salvas removidas")
        }
    }

    fun touchDevice(udn: String) {
        val updated = _state.value.devices.map { if (it.udn == udn) it.copy(lastSeen = System.currentTimeMillis()) else it }
        store.saveDevices(updated)
        _state.update { it.copy(devices = updated) }
    }

    fun runDiagnostics(includeLegacyHandshake: Boolean) {
        val device = _state.value.selected ?: return toast("Nenhuma TV selecionada")
        if (_state.value.runningDiagnostics) return
        viewModelScope.launch {
            _state.update { it.copy(runningDiagnostics = true, diagProgress = "Iniciando…") }
            val settings = _state.value.settings
            val report = diagnostics.run(
                ip = device.ip,
                includeLegacyHandshake = includeLegacyHandshake,
                remoteDescription = settings.remoteDescription,
                remoteName = settings.remoteName,
                onProgress = { step -> _state.update { it.copy(diagProgress = step) } }
            )
            store.saveReport(report)
            // Enriquece o dispositivo com o que a TV informou (modelo, nome, MAC).
            val updatedDevices = _state.value.devices.map { d ->
                if (d.udn == device.udn) d.copy(
                    name = report.tvName ?: d.name,
                    model = report.model ?: d.model,
                    mac = report.mac ?: d.mac,
                    isRenderer = d.isRenderer || report.checks.any { it.name == "Descrição UPnP" && it.status == com.guilherme.samsungtvmaster.core.CheckStatus.OK && it.detail.contains("DMR=sim") }
                ) else d
            }
            store.saveDevices(updatedDevices)
            val updatedSelected = updatedDevices.firstOrNull { it.udn == device.udn } ?: device
            _state.update {
                it.copy(
                    runningDiagnostics = false,
                    diagProgress = null,
                    report = report,
                    devices = updatedDevices,
                    selected = updatedSelected
                )
            }
            toast("Diagnóstico concluído")
        }
    }

    fun clearReport() {
        store.clearReport()
        _state.update { it.copy(report = null) }
    }

    fun pickMedia(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(media = it.media.copy(message = "Copiando arquivo para o cache do app…", busy = true)) }
            val copied = withContext(Dispatchers.IO) { copyToCache(uri) }
            if (copied == null) {
                _state.update { it.copy(media = it.media.copy(busy = false, message = "Não foi possível ler o arquivo selecionado.")) }
                return@launch
            }
            val (file, mime) = copied
            pendingMediaFile = file
            val start = mediaServer.start(_state.value.settings.mediaPort, file)
            start.onSuccess { url ->
                _state.update {
                    it.copy(
                        media = MediaStatus(
                            fileName = file.name,
                            fileSize = file.length(),
                            serverRunning = true,
                            serverUrl = url,
                            message = "Arquivo pronto em $url (mime $mime). Toque em 'Enviar para a TV'."
                        )
                    )
                }
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        media = MediaStatus(
                            fileName = file.name,
                            fileSize = file.length(),
                            serverRunning = false,
                            serverError = e.message,
                            message = "Falha ao iniciar o servidor HTTP: ${e.message ?: e.javaClass.simpleName}"
                        )
                    )
                }
            }
        }
    }

    private fun copyToCache(uri: Uri): Pair<File, String>? {
        return try {
            val resolver = context.contentResolver
            var displayName = "midia"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = cursor.getString(idx) ?: "midia"
                }
            }
            val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "midia" }
            val dir = File(context.cacheDir, "media").apply { mkdirs() }
            dir.listFiles()?.forEach { old -> if (old.name != safeName) old.delete() }
            val outFile = File(dir, safeName)
            val input = resolver.openInputStream(uri) ?: return null
            input.use { inp -> outFile.outputStream().use { out -> inp.copyTo(out, 64 * 1024) } }
            val mime = resolver.getType(uri) ?: MediaHttpServer.mimeTypeFor(safeName)
            outFile to mime
        } catch (_: Exception) {
            null
        }
    }

    fun sendMediaToTv() {
        val current = _state.value
        val device = current.selected ?: return toast("Nenhuma TV selecionada")
        val file = pendingMediaFile
        val url = current.media.serverUrl
        if (file == null || url == null || !current.media.serverRunning) {
            toast("Escolha um arquivo primeiro")
            return
        }
        if (current.media.busy) return
        viewModelScope.launch {
            _state.update { it.copy(media = it.media.copy(busy = true, message = "Falando com o renderer DLNA da TV…")) }
            val mime = MediaHttpServer.mimeTypeFor(file.name)
            val result = dlna.setAvTransportUri(device, current.settings.dmrControlTemplate, url, file.name, mime, MediaHttpServer.isVideoMime(mime))
                .mapCatching { }
                .fold(
                    onSuccess = { dlna.play(device, current.settings.dmrControlTemplate) },
                    onFailure = { Result.failure(it) }
                )
            result.onSuccess {
                val target = DlnaClient.endpointsFor(device, current.settings.dmrControlTemplate).avTransport
                _state.update {
                    it.copy(
                        media = it.media.copy(
                            busy = false,
                            dlnaTarget = target,
                            transportState = "PLAYING",
                            message = "SetAVTransportURI + Play aceitos pela TV. Se a tela ficar preta/parada, o formato pode não ser suportado (tente MP4 H.264/AAC)."
                        )
                    )
                }
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        media = it.media.copy(
                            busy = false,
                            dlnaTarget = DlnaClient.endpointsFor(device, current.settings.dmrControlTemplate).avTransport,
                            message = "A TV recusou ou não respondeu: ${e.message ?: e.javaClass.simpleName}. " +
                                "Verifique se o DMR está ativo (porta 9197) e se o celular e a TV estão no mesmo Wi-Fi."
                        )
                    )
                }
            }
        }
    }

    fun mediaPause() = mediaAction("Pausar") { device, template -> dlna.pause(device, template) }
    fun mediaStop() = mediaAction("Parar") { device, template -> dlna.stop(device, template) }
    fun mediaPlay() = mediaAction("Continuar") { device, template -> dlna.play(device, template) }

    private fun mediaAction(label: String, action: suspend (TvDevice, String) -> Result<Unit>) {
        val current = _state.value
        val device = current.selected ?: return toast("Nenhuma TV selecionada")
        if (current.media.busy) return
        viewModelScope.launch {
            _state.update { it.copy(media = it.media.copy(busy = true, message = "$label…")) }
            val result = action(device, current.settings.dmrControlTemplate)
            result.onSuccess {
                _state.update { it.copy(media = it.media.copy(busy = false, message = "$label: comando aceito")) }
            }.onFailure { e ->
                _state.update { it.copy(media = it.media.copy(busy = false, message = "$label falhou: ${e.message ?: e.javaClass.simpleName}")) }
            }
        }
    }

    fun refreshTransport() {
        val current = _state.value
        val device = current.selected ?: return toast("Nenhuma TV selecionada")
        if (current.media.busy) return
        viewModelScope.launch {
            _state.update { it.copy(media = it.media.copy(busy = true)) }
            val state = dlna.getTransportState(device, current.settings.dmrControlTemplate)
            val volume = dlna.getVolume(device, current.settings.dmrControlTemplate)
            _state.update { s ->
                s.copy(
                    media = s.media.copy(
                        busy = false,
                        transportState = state.getOrNull() ?: s.media.transportState,
                        volume = volume.getOrNull() ?: s.media.volume,
                        message = when {
                            state.isSuccess -> "Estado: ${state.getOrNull()} • Volume: ${volume.getOrNull() ?: "?"}"
                            else -> "Consulta falhou: ${state.exceptionOrNull()?.message ?: "sem resposta"}"
                        }
                    )
                )
            }
        }
    }

    fun setVolume(volume: Int) {
        val current = _state.value
        val device = current.selected ?: return toast("Nenhuma TV selecionada")
        viewModelScope.launch {
            val clamped = volume.coerceIn(0, 100)
            dlna.setVolume(device, current.settings.dmrControlTemplate, clamped)
                .onSuccess { _state.update { it.copy(media = it.media.copy(volume = clamped, message = "Volume ajustado para $clamped")) } }
                .onFailure { e -> _state.update { it.copy(media = it.media.copy(message = "Volume falhou: ${e.message}")) } }
        }
    }

    fun toggleMute() {
        val current = _state.value
        val device = current.selected ?: return toast("Nenhuma TV selecionada")
        val newMuted = !(current.media.muted ?: false)
        viewModelScope.launch {
            dlna.setMute(device, current.settings.dmrControlTemplate, newMuted)
                .onSuccess { _state.update { it.copy(media = it.media.copy(muted = newMuted, message = if (newMuted) "Mudo ativado" else "Mudo desativado")) } }
                .onFailure { e -> _state.update { it.copy(media = it.media.copy(message = "Mudo falhou: ${e.message}")) } }
        }
    }

    fun stopMediaServer() {
        mediaServer.stop()
        _state.update { it.copy(media = it.media.copy(serverRunning = false, serverUrl = null)) }
    }

    override fun onCleared() {
        super.onCleared()
        mediaServer.stop()
        client.closeNow()
    }
}
