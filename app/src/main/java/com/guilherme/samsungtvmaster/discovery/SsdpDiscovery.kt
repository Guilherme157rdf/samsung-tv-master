package com.guilherme.samsungtvmaster.discovery

import android.content.Context
import android.net.wifi.WifiManager
import com.guilherme.samsungtvmaster.core.DeviceSource
import com.guilherme.samsungtvmaster.core.DiscoveryResult
import com.guilherme.samsungtvmaster.core.TvDevice
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.Socket
import java.net.SocketTimeoutException
import javax.inject.Inject

data class SsdpResponse(
    val sourceIp: String,
    val location: String?,
    val usn: String?,
    val st: String?,
    val server: String?,
    val raw: String
)

class SsdpDiscovery @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttp: OkHttpClient
) {
    companion object {
        const val SSDP_ADDRESS = "239.255.255.250"
        const val SSDP_PORT = 1900
        val DEFAULT_TARGETS = listOf(
            "ssdp:all",
            "urn:schemas-upnp-org:device:MediaRenderer:1",
            "urn:dial-multiscreen-org:service:dial:1",
            "urn:samsung.com:device:RemoteControlReceiver:1"
        )

    fun buildMSearch(st: String, mxSeconds: Int = 1): String = buildString {
        append("M-SEARCH * HTTP/1.1\r\n")
        append("HOST: $SSDP_ADDRESS:$SSDP_PORT\r\n")
        append("MAN: \"ssdp:discover\"\r\n")
        append("MX: $mxSeconds\r\n")
        append("ST: $st\r\n")
        append("\r\n")
    }

    fun parseHeaders(raw: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        raw.lineSequence().drop(1).forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                val key = line.substring(0, idx).trim().lowercase()
                val value = line.substring(idx + 1).trim()
                if (key.isNotEmpty()) result[key] = value
            }
        }
        return result
    }
    }

    suspend fun discover(timeoutMs: Long = 4_000): DiscoveryResult = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        val messages = mutableListOf<String>()
        val unicastTargets = buildList {
            add("255.255.255.255")
            LocalNetworkInfo.current(context).broadcast?.let { add(it) }
        }.distinct()
        val raw = searchRaw(timeoutMs = timeoutMs, unicastTargets = unicastTargets, messages = messages)
        val byUdn = LinkedHashMap<String, TvDevice>()
        for (resp in raw) {
            val location = resp.location ?: continue
            val xml = fetchDescription(location)
            if (xml == null) {
                messages += "Resposta de ${resp.sourceIp}, mas o XML em $location não pôde ser lido."
                continue
            }
            val desc = DeviceDescriptionParser.parse(xml) ?: continue
            val looksSamsung = desc.manufacturer.contains("samsung", true) ||
                desc.friendlyName.contains("samsung", true) ||
                desc.modelName.uppercase().startsWith("UN") ||
                desc.modelName.uppercase().startsWith("UE")
            if (!looksSamsung && !desc.isRenderer) continue
            val host = runCatching { java.net.URI(location).host }.getOrNull() ?: resp.sourceIp
            val device = TvDevice(
                udn = desc.udn.ifBlank { "ssdp:${resp.usn ?: resp.sourceIp}" },
                name = desc.friendlyName,
                model = desc.modelName,
                manufacturer = desc.manufacturer,
                ip = host,
                mac = desc.mac,
                location = location,
                source = DeviceSource.SSDP,
                lastSeen = System.currentTimeMillis(),
                isRenderer = desc.isRenderer,
                avTransportControlUrl = DeviceDescriptionParser.resolveUrl(location, desc.avTransportControlUrl),
                renderingControlUrl = DeviceDescriptionParser.resolveUrl(location, desc.renderingControlUrl)
            )
            val existing = byUdn[device.udn]
            if (existing == null || (existing.isRenderer.not() && device.isRenderer)) {
                byUdn[device.udn] = device
            }
        }
        if (byUdn.isEmpty()) {
            for (device in scanFallback(messages)) {
                byUdn[device.udn] = device
            }
        }
        if (raw.isEmpty()) messages += "Nenhuma resposta SSDP recebida em ${timeoutMs}ms."
        DiscoveryResult(
            devices = byUdn.values.sortedWith(compareBy({ !it.isRenderer }, { it.displayName })),
            messages = messages,
            durationMs = System.currentTimeMillis() - started
        )
    }

    suspend fun searchRaw(
        timeoutMs: Long = 4_000,
        targets: List<String> = DEFAULT_TARGETS,
        unicastTargets: List<String> = emptyList(),
        messages: MutableList<String> = mutableListOf()
    ): List<SsdpResponse> = withContext(Dispatchers.IO) {
        val found = LinkedHashMap<String, SsdpResponse>()
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = runCatching {
            wifi?.createMulticastLock("tv-master-ssdp")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()
        var socket: MulticastSocket? = null
        try {
            socket = MulticastSocket(null).apply {
                reuseAddress = true
                runCatching { setBroadcast(true) }
                soTimeout = 350
                bind(InetSocketAddress(0))
                try {
                    joinGroup(InetAddress.getByName(SSDP_ADDRESS))
                } catch (e: Exception) {
                    messages += "Não foi possível entrar no grupo multicast SSDP: ${e.message}"
                }
                try {
                    timeToLive = 4
                } catch (_: Exception) {
                }
            }
            val group = InetAddress.getByName(SSDP_ADDRESS)
            val deadline = System.currentTimeMillis() + timeoutMs
            var lastSend = 0L
            var round = 0
            val buf = ByteArray(8192)
            while (System.currentTimeMillis() < deadline) {
                val now = System.currentTimeMillis()
                if (now - lastSend >= 900 && round < 3 * targets.size) {
                    val target = targets[(round / 3) % targets.size]
                    val message = buildMSearch(target, mxSeconds = 1)
                    val bytes = message.toByteArray(Charsets.US_ASCII)
                    runCatching { socket.send(DatagramPacket(bytes, bytes.size, group, SSDP_PORT)) }
                    for (ip in unicastTargets) {
                        runCatching {
                            socket.send(DatagramPacket(bytes, bytes.size, InetAddress.getByName(ip), SSDP_PORT))
                        }
                    }
                    lastSend = now
                    round++
                }
                val packet = DatagramPacket(buf, buf.size)
                try {
                    socket.receive(packet)
                    val text = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                    val headers = parseHeaders(text)
                    val location = headers["location"]
                    val usn = headers["usn"]
                    val ip = packet.address.hostAddress ?: ""
                    val key = (location ?: usn ?: "$ip:${headers["st"]}") + "|" + (headers["st"] ?: "")
                    if (!found.containsKey(key)) {
                        found[key] = SsdpResponse(
                            sourceIp = ip,
                            location = location,
                            usn = usn,
                            st = headers["st"],
                            server = headers["server"],
                            raw = text
                        )
                    }
                } catch (_: SocketTimeoutException) {
                } catch (_: Exception) {
                }
            }
        } catch (e: Exception) {
            messages += "Falha no SSDP: ${e.message ?: e.javaClass.simpleName}"
        } finally {
            runCatching { socket?.close() }
            runCatching { lock?.release() }
        }
        found.values.toList()
    }

    /**
     * Fallback quando multicast/SSDP não responde (roteador com isolamento, permissão
     * ou multicast filtrado): varredura TCP curta na sub-rede do celular.
     */
    private suspend fun scanFallback(messages: MutableList<String>): List<TvDevice> =
        withContext(Dispatchers.IO) {
            val info = LocalNetworkInfo.current(context)
            val hosts = LocalNetworkInfo.subnetHosts(info, maxHosts = 512)
            if (hosts.isEmpty()) {
                messages += "Varredura TCP ignorada: IP/sub-rede do celular não identificado (Wi-Fi conectado?)."
                return@withContext emptyList()
            }
            messages += "SSDP sem resposta: varrendo ${hosts.size} hosts da sub-rede em TCP 55000/9197…"
            val semaphore = Semaphore(48)
            val devices = hosts.map { host ->
                async { semaphore.withPermit { probeTvHost(host) } }
            }.awaitAll().filterNotNull()
            if (devices.isNotEmpty()) {
                messages += "Varredura TCP encontrou ${devices.size} host(s) com porta de TV aberta."
            }
            devices
        }

    private fun probeTvHost(ip: String): TvDevice? {
        val legacyOpen = tcpPortOpen(ip, 55000, timeoutMs = 350)
        val dmrOpen = tcpPortOpen(ip, 9197, timeoutMs = 350)
        if (!legacyOpen && !dmrOpen) return null

        val location = "http://$ip:9197/dmr"
        if (dmrOpen) {
            val desc = fetchDescription(location)?.let(DeviceDescriptionParser::parse)
            if (desc != null) {
                return TvDevice(
                    udn = desc.udn.ifBlank { "scan:$ip" },
                    name = desc.friendlyName,
                    model = desc.modelName,
                    manufacturer = desc.manufacturer,
                    ip = ip,
                    mac = desc.mac,
                    location = location,
                    source = DeviceSource.SCAN,
                    lastSeen = System.currentTimeMillis(),
                    isRenderer = desc.isRenderer,
                    avTransportControlUrl = DeviceDescriptionParser.resolveUrl(location, desc.avTransportControlUrl),
                    renderingControlUrl = DeviceDescriptionParser.resolveUrl(location, desc.renderingControlUrl)
                )
            }
        }
        if (legacyOpen || dmrOpen) {
            return TvDevice(
                udn = "scan:$ip",
                name = "TV candidata ($ip)",
                model = "",
                manufacturer = "",
                ip = ip,
                location = if (dmrOpen) location else null,
                source = DeviceSource.SCAN,
                lastSeen = System.currentTimeMillis(),
                isRenderer = dmrOpen
            )
        }
        return null
    }

    private fun tcpPortOpen(ip: String, port: Int, timeoutMs: Int): Boolean = runCatching {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(InetAddress.getByName(ip), port), timeoutMs)
            true
        }
    }.getOrDefault(false)

    fun fetchDescription(location: String): String? = runCatching {
        val request = Request.Builder().url(location).get().build()
        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.string()?.take(256 * 1024)
        }
    }.getOrNull()
}
