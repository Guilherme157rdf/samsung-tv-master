package com.guilherme.samsungtvmaster.diag

import android.content.Context
import com.guilherme.samsungtvmaster.core.CheckStatus
import com.guilherme.samsungtvmaster.core.DiagnosticCheck
import com.guilherme.samsungtvmaster.core.DiagnosticReport
import com.guilherme.samsungtvmaster.discovery.DeviceDescriptionParser
import com.guilherme.samsungtvmaster.discovery.LocalNetworkInfo
import com.guilherme.samsungtvmaster.discovery.SsdpDiscovery
import dagger.hilt.android.qualifiers.ApplicationContext
import com.guilherme.samsungtvmaster.remote.ConnectResult
import com.guilherme.samsungtvmaster.remote.LegacyRemoteClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Diagnóstico honesto: apenas mede o que foi possível medir e marca
 * INCONCLUSIVO quando não houve resposta (ex.: tempo esgotado, firewall).
 */
@Singleton
class Diagnostics @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttp: OkHttpClient,
    private val ssdp: SsdpDiscovery
) {
    suspend fun run(
        ip: String,
        includeLegacyHandshake: Boolean = false,
        remoteDescription: String = "Android Remote",
        remoteName: String = "TV Master",
        onProgress: (String) -> Unit = {}
    ): DiagnosticReport {
        val cleanIp = ip.trim()
        val checks = mutableListOf<DiagnosticCheck>()

        onProgress("Verificando Wi-Fi, permissões e sub-rede do celular…")
        checks += checkLocalNetwork(cleanIp)

        onProgress("Testando portas TCP…")
        for (port in TCP_PORTS) {
            checks += checkTcp(cleanIp, port)
        }

        onProgress("Consultando API Tizen (porta 8001)…")
        checks += checkTizenApi(cleanIp)

        onProgress("Procurando respostas SSDP…")
        val messages = mutableListOf<String>()
        val ssdpResponses = runCatching {
            ssdp.searchRaw(
                timeoutMs = 3_500,
                targets = listOf("ssdp:all", "urn:schemas-upnp-org:device:MediaRenderer:1"),
                unicastTargets = listOf(cleanIp),
                messages = messages
            )
        }.getOrElse { emptyList() }
        val mine = ssdpResponses.filter {
            it.sourceIp == cleanIp || (it.location?.contains(cleanIp) == true) || (it.usn?.contains(cleanIp) == true)
        }
        checks += DiagnosticCheck(
            name = "SSDP M-SEARCH (239.255.255.250:1900)",
            target = cleanIp,
            status = if (mine.isNotEmpty()) CheckStatus.OK else CheckStatus.INCONCLUSIVO,
            detail = if (mine.isNotEmpty()) {
                "TV respondeu ${mine.size} anúncio(s): ${mine.mapNotNull { it.st }.distinct().joinToString(", ")}"
            } else {
                "Nenhuma resposta vinda deste IP (${ssdpResponses.size} respostas de outros endereços). " +
                    "Multicast pode estar bloqueado no roteador; descoberta manual por IP continua válida."
            }
        )

        onProgress("Lendo descrição UPnP…")
        val description = readDescription(cleanIp, mine.mapNotNull { it.location })
        checks += description.check

        var tvName: String? = description.friendlyName
        var model: String? = description.modelName
        var mac: String? = description.mac

        if (includeLegacyHandshake) {
            onProgress("Testando handshake na porta 55000 (aceite na TV se aparecer o pedido)…")
            val legacy = checkLegacyHandshake(cleanIp, remoteDescription, remoteName)
            checks += legacy
        } else {
            checks += DiagnosticCheck(
                name = "Handshake legado (TCP 55000)",
                target = "$cleanIp:55000",
                status = CheckStatus.NAO_EXECUTADO,
                detail = "Não executado (evita exibir pedido de autorização na TV sem confirmação). Use a opção de handshake se quiser testar."
            )
        }

        return DiagnosticReport(
            id = System.currentTimeMillis(),
            timestamp = System.currentTimeMillis(),
            ip = cleanIp,
            checks = checks,
            tvName = tvName,
            model = model,
            mac = mac
        )
    }

    private fun checkLocalNetwork(targetIp: String): DiagnosticCheck {
        val info = LocalNetworkInfo.current(context)
        val sameSubnet = LocalNetworkInfo.sameSubnet(info, targetIp)
        val permissionText = if (info.wifiAccessGranted) {
            "permissões Wi-Fi/localização concedidas"
        } else {
            "permissão Wi-Fi/localização negada ou não pedida (NEARBY_WIFI_DEVICES/Localização)"
        }
        val detail = buildString {
            append(if (info.hasNetwork) "Rede ativa" else "Sem rede ativa")
            append(if (info.isWifi) " por Wi-Fi" else " (não é Wi-Fi)")
            if (!info.ssid.isNullOrBlank()) append("; SSID=${info.ssid}")
            if (!info.ip.isNullOrBlank()) {
                append("; IP do celular=${info.ip}")
                info.prefixLength?.let { append("/$it") }
            }
            info.gateway?.let { append("; gateway=$it") }
            info.broadcast?.let { append("; broadcast=$it") }
            append("; $permissionText")
            append(
                when (sameSubnet) {
                    true -> "; TV $targetIp está na mesma sub-rede do celular"
                    false -> "; ATENÇÃO: TV $targetIp está em outra sub-rede — não vai conectar por IP direto"
                    null -> "; não foi possível confirmar a sub-rede"
                }
            )
            if (!info.wifiAccessGranted) {
                append(". Reabra o app e aceite as permissões de Wi-Fi/localização; Bluetooth não é necessário.")
            }
        }
        val status = when {
            !info.hasNetwork || info.ip.isNullOrBlank() -> CheckStatus.FALHOU
            sameSubnet == false -> CheckStatus.FALHOU
            info.isWifi && info.wifiAccessGranted && sameSubnet == true -> CheckStatus.OK
            else -> CheckStatus.INCONCLUSIVO
        }
        return DiagnosticCheck(
            name = "Rede do celular (Wi-Fi/permissões)",
            target = "Android • alvo $targetIp",
            status = status,
            detail = detail
        )
    }

    private suspend fun checkTcp(ip: String, port: Int): DiagnosticCheck = withContext(Dispatchers.IO) {
        val name = when (port) {
            55000 -> "TCP 55000 (controle legado)"
            8001 -> "TCP 8001 (WebSocket/REST Tizen)"
            8002 -> "TCP 8002 (WebSocket legado)"
            9197 -> "TCP 9197 (DLNA/DMR)"
            8080 -> "TCP 8080 (HTTP secundário)"
            else -> "TCP $port"
        }
        val target = "$ip:$port"
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), 2_000)
            }
            DiagnosticCheck(
                name = name,
                target = target,
                status = CheckStatus.OK,
                detail = when (port) {
                    55000 -> "Porta aberta: indício forte do protocolo legado (pré-2016). Confirme com o handshake."
                    8001 -> "Porta aberta: indício de API WebSocket/REST (Tizen 2016+), que esta TV não deveria ter."
                    8002 -> "Porta aberta: pode ser o WebSocket de controle usado por versões antigas de apps móveis."
                    9197 -> "Porta aberta: provável renderer DLNA/UPnP (DMR) disponível."
                    else -> "Porta aberta."
                }
            )
        } catch (e: Exception) {
            DiagnosticCheck(
                name = name,
                target = target,
                status = CheckStatus.FALHOU,
                detail = describeSocketError(e)
            )
        }
    }

    private suspend fun checkTizenApi(ip: String): DiagnosticCheck = withContext(Dispatchers.IO) {
        val url = "http://$ip:8001/api/v2/"
        try {
            val request = Request.Builder().url(url).get().build()
            okHttp.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty().take(400)
                if (response.isSuccessful && body.contains("\"device\"", ignoreCase = true)) {
                    DiagnosticCheck(
                        name = "HTTP GET /api/v2/ (Tizen)",
                        target = url,
                        status = CheckStatus.OK,
                        detail = "API Tizen respondeu. Isso indicaria TV 2016+; para a UN32J4300 (2015) seria inesperado. Resposta: ${body.take(180)}"
                    )
                } else {
                    DiagnosticCheck(
                        name = "HTTP GET /api/v2/ (Tizen)",
                        target = url,
                        status = CheckStatus.FALHOU,
                        detail = "HTTP ${response.code}: sem API Tizen (esperado em TV 2015)."
                    )
                }
            }
        } catch (e: Exception) {
            DiagnosticCheck(
                name = "HTTP GET /api/v2/ (Tizen)",
                target = url,
                status = CheckStatus.FALHOU,
                detail = "Não respondeu: ${e.message ?: e.javaClass.simpleName} (esperado se a porta 8001 estiver fechada)."
            )
        }
    }

    private data class DescriptionResult(
        val check: DiagnosticCheck,
        val friendlyName: String? = null,
        val modelName: String? = null,
        val mac: String? = null
    )

    private suspend fun readDescription(ip: String, locations: List<String>): DescriptionResult = withContext(Dispatchers.IO) {
        val candidates = (locations + "http://$ip:9197/dmr").distinct()
        val errors = mutableListOf<String>()
        for (url in candidates) {
            try {
                val request = Request.Builder().url(url).get().build()
                okHttp.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        errors += "$url → HTTP ${response.code}"
                        return@use
                    }
                    val xml = response.body?.string().orEmpty().take(256 * 1024)
                    val desc = DeviceDescriptionParser.parse(xml)
                    if (desc == null) {
                        errors += "$url → XML sem campos UPnP reconhecíveis"
                    } else {
                        return@withContext DescriptionResult(
                            check = DiagnosticCheck(
                                name = "Descrição UPnP",
                                target = url,
                                status = CheckStatus.OK,
                                detail = "friendlyName=\"${desc.friendlyName}\", model=\"${desc.modelName}\", fabricante=\"${desc.manufacturer}\", UDN=\"${desc.udn}\", DMR=${if (desc.isRenderer) "sim" else "não"}",
                                ),
                            friendlyName = desc.friendlyName.ifBlank { null },
                            modelName = desc.modelName.ifBlank { null },
                            mac = desc.mac
                        )
                    }
                }
            } catch (e: Exception) {
                errors += "$url → ${e.message ?: e.javaClass.simpleName}"
            }
        }
        DescriptionResult(
            check = DiagnosticCheck(
                name = "Descrição UPnP",
                target = "http://$ip:9197/dmr",
                status = CheckStatus.FALHOU,
                detail = "Não foi possível ler a descrição UPnP. Tentativas: ${errors.joinToString(" | ").take(300)}"
            )
        )
    }

    private suspend fun checkLegacyHandshake(ip: String, description: String, name: String): DiagnosticCheck {
        val client = LegacyRemoteClient()
        var pending = false
        val result = client.connect(
            ip = ip,
            description = description,
            name = name,
            authorizeTimeoutMs = 25_000,
            onAwaitingAuthorization = { pending = true }
        )
        client.disconnect()
        return when (result) {
            is ConnectResult.Granted -> DiagnosticCheck(
                name = "Handshake legado (TCP 55000)",
                target = "$ip:55000",
                status = CheckStatus.OK,
                detail = "Acesso concedido pela TV \"${result.tvName}\". Protocolo legado confirmado na prática."
            )
            is ConnectResult.Denied -> DiagnosticCheck(
                name = "Handshake legado (TCP 55000)",
                target = "$ip:55000",
                status = CheckStatus.FALHOU,
                detail = result.reason
            )
            is ConnectResult.Failure -> DiagnosticCheck(
                name = "Handshake legado (TCP 55000)",
                target = "$ip:55000",
                status = if (pending) CheckStatus.INCONCLUSIVO else CheckStatus.FALHOU,
                detail = if (pending) {
                    "A TV exibiu pedido de autorização, mas ele não foi aceito a tempo. ${result.reason}"
                } else result.reason
            )
        }
    }

    private fun describeSocketError(e: Exception): String = when (e) {
        is java.net.SocketTimeoutException -> "Tempo esgotado ao conectar (host pode estar inacessível ou filtrado)."
        is java.net.ConnectException -> "Conexão recusada (porta fechada ou host ativo sem o serviço)."
        is java.net.NoRouteToHostException -> "Sem rota para o IP (TV desligada, outro Wi-Fi ou IP mudou)."
        else -> e.message ?: e.javaClass.simpleName
    }

    companion object {
        val TCP_PORTS = listOf(55000, 8001, 8002, 9197, 8080)
    }
}
