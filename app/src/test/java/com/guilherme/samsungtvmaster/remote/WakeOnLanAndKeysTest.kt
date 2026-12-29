package com.guilherme.samsungtvmaster.remote

import com.guilherme.samsungtvmaster.core.RemoteKey
import com.guilherme.samsungtvmaster.core.TvDevice
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeOnLanAndKeysTest {

    @Test
    fun `magic packet has 6 ff bytes followed by 16 copies of mac`() {
        val packet = WakeOnLan.magicPacket("aa:bb:cc:dd:ee:ff")
        assertNotNull(packet)
        packet!!
        assertEquals(102, packet.size)
        assertArrayEquals(ByteArray(6) { 0xFF.toByte() }, packet.copyOfRange(0, 6))
        val mac = byteArrayOf(0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(), 0xDD.toByte(), 0xEE.toByte(), 0xFF.toByte())
        for (i in 0 until 16) {
            assertArrayEquals(mac, packet.copyOfRange(6 + i * 6, 6 + i * 6 + 6))
        }
    }

    @Test
    fun `magic packet accepts mac without separators and rejects invalid`() {
        assertArrayEquals(WakeOnLan.magicPacket("AA:BB:CC:DD:EE:FF"), WakeOnLan.magicPacket("aabbccddeeff"))
        assertNull(WakeOnLan.magicPacket("AA:BB:CC"))
        assertNull(WakeOnLan.magicPacket("ZZ:BB:CC:DD:EE:FF"))
    }

    @Test
    fun `normalizeMac formats hex to uppercase colon pairs`() {
        assertEquals("AA:BB:CC:DD:EE:FF", TvDevice.normalizeMac("aabbccddeeff"))
        assertEquals("AA:BB:CC:DD:EE:FF", TvDevice.normalizeMac("aa-bb-cc-dd-ee-ff"))
        assertNull(TvDevice.normalizeMac("12345"))
    }

    @Test
    fun `remote keys have unique names and legacy keys`() {
        assertEquals(RemoteKey.entries.size, RemoteKey.entries.map { it.name }.toSet().size)
        assertEquals(RemoteKey.entries.size, RemoteKey.entries.map { it.legacyKey }.toSet().size)
        assertTrue(RemoteKey.entries.all { it.legacyKey.startsWith("KEY_") })
        assertEquals(RemoteKey.POWER_OFF, RemoteKey.fromId("POWER_OFF"))
        assertNull(RemoteKey.fromId("NAO_EXISTE"))
    }

    @Test
    fun `favorites keys are all valid remote keys`() {
        val favorites = RemoteKey.favorites()
        assertTrue(favorites.size >= 8)
        assertTrue(favorites.contains(RemoteKey.POWER_OFF))
        assertTrue(favorites.contains(RemoteKey.VOL_UP))
    }
}
