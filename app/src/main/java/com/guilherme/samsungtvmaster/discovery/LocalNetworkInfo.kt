package com.guilherme.samsungtvmaster.discovery

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/**
 * Informação da rede local do próprio celular (Wi-Fi, IP, sub-rede e permissões).
 * Usado pelo diagnóstico e pela varredura de fallback; não envia nada para fora.
 */
object LocalNetworkInfo {
    data class Info(
        val hasNetwork: Boolean,
        val isWifi: Boolean,
        val ssid: String?,
        val ip: String?,
        val prefixLength: Int?,
        val gateway: String?,
        val network: String?,
        val broadcast: String?,
        val nearbyWifiGranted: Boolean,
        val fineLocationGranted: Boolean
    ) {
        val wifiAccessGranted: Boolean get() = nearbyWifiGranted || fineLocationGranted
    }

    fun runtimePermissions(): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }
        add(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    fun missingRuntimePermissions(context: Context): List<String> =
        runtimePermissions().filter { permission ->
            context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED
        }

    fun hasWifiAccessPermission(context: Context): Boolean =
        missingRuntimePermissions(context).isEmpty()

    fun current(context: Context): Info {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = runCatching { cm?.activeNetwork }.getOrNull()
        val capabilities = network?.let { runCatching { cm?.getNetworkCapabilities(it) }.getOrNull() }
        val isWifi = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val linkProps = network?.let { runCatching { cm?.getLinkProperties(it) }.getOrNull() }

        var ip: String? = null
        var prefix: Int? = null
        linkProps?.linkAddresses?.forEach { link ->
            val address = link.address
            if (address is Inet4Address && !address.isLoopbackAddress && !address.isLinkLocalAddress) {
                ip = address.hostAddress
                prefix = link.prefixLength
                return@forEach
            }
        }
        if (ip == null) {
            val fallback = firstLocalIpv4()
            ip = fallback?.first
            prefix = fallback?.second ?: 24
        }

        val gateway = linkProps?.routes?.firstOrNull { it.isDefaultRoute }?.gateway
            ?.takeIf { it is Inet4Address }?.hostAddress

        val ssid = runCatching {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wifi?.connectionInfo?.ssid?.trim('"')?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
        }.getOrNull()

        val parsedIp = ip?.let(::parseIpv4)
        val parsedPrefix = prefix?.takeIf { it in 0..32 }
        val networkNum = if (parsedIp != null && parsedPrefix != null) parsedIp and mask(parsedPrefix) else null

        val fineGranted = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val nearbyGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            fineGranted
        }

        return Info(
            hasNetwork = network != null,
            isWifi = isWifi,
            ssid = ssid,
            ip = ip,
            prefixLength = parsedPrefix,
            gateway = gateway,
            network = networkNum?.let(::toIpv4),
            broadcast = if (networkNum != null && parsedPrefix != null) {
                toIpv4(networkNum or (mask(parsedPrefix).inv() and 0xFFFFFFFFL))
            } else null,
            nearbyWifiGranted = nearbyGranted,
            fineLocationGranted = fineGranted
        )
    }

    fun sameSubnet(info: Info, targetIp: String): Boolean? {
        val own = parseIpv4(info.ip ?: return null) ?: return null
        val prefix = info.prefixLength ?: return null
        val target = parseIpv4(targetIp.trim()) ?: return false
        val mask = mask(prefix)
        return (own and mask) == (target and mask)
    }

    /**
     * Hosts da sub-rede do celular para varredura TCP curta. Redes maiores que /23
     * são limitadas ao /23 do aparelho para não varrer milhares de endereços.
     */
    fun subnetHosts(info: Info, maxHosts: Int = 512): List<String> {
        val own = parseIpv4(info.ip ?: return emptyList()) ?: return emptyList()
        val prefix = info.prefixLength ?: 24
        val scanPrefix = if (prefix >= 24) prefix else maxOf(prefix, 23).coerceIn(0, 32)
        val m = mask(scanPrefix)
        val network = (own and m).toLong() and 0xFFFFFFFFL
        val broadcast = network or (m.inv().toLong() and 0xFFFFFFFFL)
        if (broadcast - network > maxHosts + 2L) return emptyList()
        return (network + 1 until broadcast).mapNotNull { value ->
            val ipText = toIpv4(value)
            if (ipText == info.ip) null else ipText
        }
    }

    private fun firstLocalIpv4(): Pair<String, Int>? = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList()?.asSequence()
            ?.filter { it.isUp && !it.isLoopback }
            ?.flatMap { it.inetAddresses.toList() }
            ?.filterIsInstance<Inet4Address>()
            ?.firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
            ?.let { it.hostAddress to 24 }
    }.getOrNull()

    private fun mask(prefix: Int): Long =
        if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL

    private fun parseIpv4(text: String): Long? {
        val parts = text.trim().split(".")
        if (parts.size != 4) return null
        var value = 0L
        for (part in parts) {
            val n = part.toIntOrNull() ?: return null
            if (n !in 0..255) return null
            value = (value shl 8) or n.toLong()
        }
        return value
    }

    private fun toIpv4(value: Long): String {
        val v = value and 0xFFFFFFFFL
        return "${(v shr 24) and 0xFF}.${(v shr 16) and 0xFF}.${(v shr 8) and 0xFF}.${v and 0xFF}"
    }
}
