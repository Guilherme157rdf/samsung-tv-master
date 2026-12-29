package com.guilherme.samsungtvmaster.remote

import com.guilherme.samsungtvmaster.core.TvDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface

/**
 * Wake-on-LAN: envia o "magic packet" (6x 0xFF + 16x MAC) em broadcast UDP.
 * A TV precisa ter WOL habilitado nas configurações de rede e estar em standby
 * com a rede ativa; em modelos de entrada isso pode não existir.
 */
object WakeOnLan {

    fun magicPacket(mac: String): ByteArray? {
        val normalized = TvDevice.normalizeMac(mac) ?: return null
        val macBytes = normalized.split(":").map { it.toInt(16).toByte() }
        val packet = ByteArray(6 + 16 * 6)
        for (i in 0 until 6) packet[i] = 0xFF.toByte()
        for (i in 0 until 16) {
            for (j in 0 until 6) packet[6 + i * 6 + j] = macBytes[j]
        }
        return packet
    }

    suspend fun wake(mac: String, ip: String? = null, port: Int = 9): Result<Unit> = withContext(Dispatchers.IO) {
        val packet = magicPacket(mac) ?: return@withContext Result.failure(IllegalArgumentException("MAC inválido: use 12 dígitos hexadecimais"))
        val targets = LinkedHashSet<InetAddress>()
        runCatching { targets += InetAddress.getByName("255.255.255.255") }
        runCatching {
            NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.forEach { nif ->
                nif.interfaceAddresses.forEach { addr ->
                    addr.broadcast?.let { targets += it }
                }
            }
        }
        if (targets.isEmpty()) return@withContext Result.failure(IllegalStateException("Nenhuma interface de rede ativa para enviar broadcast"))
        try {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                var sent = 0
                for (target in targets) {
                    for (p in intArrayOf(port, 7)) {
                        runCatching {
                            socket.send(DatagramPacket(packet, packet.size, target, p))
                            sent++
                        }
                    }
                }
                if (sent == 0) Result.failure(IllegalStateException("Não foi possível enviar o pacote WOL"))
                else Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
