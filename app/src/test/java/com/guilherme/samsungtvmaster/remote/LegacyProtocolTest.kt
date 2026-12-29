package com.guilherme.samsungtvmaster.remote

import com.guilherme.samsungtvmaster.core.RemoteKey
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyProtocolTest {

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
    private fun bytes(hex: String): ByteArray = ByteArray(hex.length / 2) { i ->
        hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
    }

    @Test
    fun `handshake matches reference bytes from samsungctl format`() {
        val expected = "0000002800640014005157356b636d39705a4342535a5731766447553d00000c0056485a4e59584e305a58493d"
        val actual = LegacyProtocol.handshake(description = "Android Remote", id = "", name = "TvMaster")
        assertEquals(expected, hex(actual))
    }

    @Test
    fun `KEY_VOLUP matches reference bytes`() {
        val expected = "00000011000000000c005330565a58315a5054465651"
        assertEquals(expected, hex(LegacyProtocol.key(RemoteKey.VOL_UP)))
    }

    @Test
    fun `KEY_POWEROFF matches reference bytes`() {
        val expected = "000000150000000010005330565a583142505630565354305a47"
        assertEquals(expected, hex(LegacyProtocol.key(RemoteKey.POWER_OFF)))
    }

    @Test
    fun `key payload starts with three zero bytes and base64 key`() {
        val packet = LegacyProtocol.key(RemoteKey.ENTER)
        // 3 header bytes + [len=12][0] + payload (3 zero bytes + [len=12][0] + 12 base64 bytes)
        assertEquals(22, packet.size)
        assertEquals("0000000c00", hex(packet.copyOfRange(5, 10)))
        assertEquals("S0VZX0VOVEVS", String(packet.copyOfRange(10, 22), Charsets.US_ASCII))
        assertEquals("0000000c00", hex(packet.copyOfRange(0, 5)))
    }

    @Test
    fun `parser returns AccessGranted with tv name`() {
        // header 00 00 00, tvNameLen=02 00, "TV", responseLen=04 00, 64 00 01 00
        val raw = bytes("00000002005456040064000100")
        val parsed = LegacyResponseParser.parse(raw)
        assertTrue(parsed is LegacyResponse.AccessGranted)
        assertEquals("TV", (parsed as LegacyResponse.AccessGranted).tvName)
    }

    @Test
    fun `parser returns AccessDenied`() {
        val raw = bytes("00000002005456040064000000")
        val parsed = LegacyResponseParser.parse(raw)
        assertTrue(parsed is LegacyResponse.AccessDenied)
    }

    @Test
    fun `parser returns ControlAccepted`() {
        val raw = bytes("00000002005456040000000000")
        val parsed = LegacyResponseParser.parse(raw)
        assertTrue(parsed is LegacyResponse.ControlAccepted)
    }

    @Test
    fun `parser returns AuthorizationPending for 0x0a`() {
        val raw = bytes("00000001005401000a")
        val parsed = LegacyResponseParser.parse(raw, isHandshake = true)
        assertTrue(parsed is LegacyResponse.AuthorizationPending)
    }

    @Test
    fun `parser returns AuthorizationCancelled for 0x65`() {
        val raw = bytes("000000010054010065")
        val parsed = LegacyResponseParser.parse(raw, isHandshake = true)
        assertTrue(parsed is LegacyResponse.AuthorizationCancelled)
    }

    @Test
    fun `parser reports malformed on short and truncated input`() {
        assertTrue(LegacyResponseParser.parse(byteArrayOf(0, 0, 0)) is LegacyResponse.Malformed)
        // declares tvNameLen 10 but only 2 bytes follow
        assertTrue(LegacyResponseParser.parse(bytes("0000000a0000")) is LegacyResponse.Malformed)
        // declares responseLen 4 but has 1 byte
        assertTrue(LegacyResponseParser.parse(bytes("0000000000040000")) is LegacyResponse.Malformed)
    }

    @Test
    fun `parser returns Unknown for unrecognized body`() {
        val raw = bytes("000000020054560400deadbeef")
        val parsed = LegacyResponseParser.parse(raw)
        assertTrue(parsed is LegacyResponse.Unknown)
        assertEquals(0xde, (parsed as LegacyResponse.Unknown).code)
        assertEquals("deadbeef", parsed.payloadHex)
    }

    @Test
    fun `all remote keys serialize under 255 bytes`() {
        for (key in RemoteKey.entries) {
            val packet = LegacyProtocol.key(key)
            assertTrue("${key.legacyKey} too long", packet.size < 255)
            assertArrayEquals(bytes("000000"), packet.copyOfRange(0, 3))
        }
    }
}
