package com.guilherme.samsungtvmaster.discovery

import com.guilherme.samsungtvmaster.media.DlnaClient
import com.guilherme.samsungtvmaster.media.MediaHttpServer
import com.guilherme.samsungtvmaster.core.TvDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryAndMediaTest {

    private val samsungRendererXml = """
        <?xml version="1.0" encoding="utf-8"?>
        <root xmlns="urn:schemas-upnp-org:device-1-0" xmlns:sec="http://www.sec.co.kr/">
          <specVersion><major>1</major><minor>0</minor></specVersion>
          <device>
            <deviceType>urn:schemas-upnp-org:device:MediaRenderer:1</deviceType>
            <friendlyName>[TV] Samsung 32 J4300</friendlyName>
            <manufacturer>Samsung Electronics</manufacturer>
            <modelName>UN32J4300</modelName>
            <UDN>uuid:12345678-aaaa-bbbb-cccc-1234567890ab</UDN>
            <sec:WiFiMac>AA:BB:CC:DD:EE:FF</sec:WiFiMac>
            <serviceList>
              <service>
                <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                <controlURL>/upnp/control/AVTransport1</controlURL>
              </service>
              <service>
                <serviceType>urn:schemas-upnp-org:service:RenderingControl:1</serviceType>
                <controlURL>/upnp/control/RenderingControl1</controlURL>
              </service>
            </serviceList>
          </device>
        </root>
    """.trimIndent()

    @Test
    fun `parses samsung renderer description with namespaced mac and control urls`() {
        val desc = DeviceDescriptionParser.parse(samsungRendererXml)
        assertNotNull(desc)
        desc!!
        assertEquals("[TV] Samsung 32 J4300", desc.friendlyName)
        assertEquals("Samsung Electronics", desc.manufacturer)
        assertEquals("UN32J4300", desc.modelName)
        assertEquals("uuid:12345678-aaaa-bbbb-cccc-1234567890ab", desc.udn)
        assertEquals("AA:BB:CC:DD:EE:FF", desc.mac)
        assertTrue(desc.isRenderer)
        assertEquals("/upnp/control/AVTransport1", desc.avTransportControlUrl)
        assertEquals("/upnp/control/RenderingControl1", desc.renderingControlUrl)
    }

    @Test
    fun `returns null for unrelated xml`() {
        assertNull(DeviceDescriptionParser.parse("<root><foo>bar</foo></root>"))
    }

    @Test
    fun `resolves relative control url against description location`() {
        val resolved = DeviceDescriptionParser.resolveUrl("http://192.168.18.239:9197/dmr/description.xml", "/upnp/control/AVTransport1")
        assertEquals("http://192.168.18.239:9197/upnp/control/AVTransport1", resolved)
        assertEquals("http://192.168.18.239:9197/absolute", DeviceDescriptionParser.resolveUrl("http://x/desc.xml", "http://192.168.18.239:9197/absolute"))
        assertNull(DeviceDescriptionParser.resolveUrl("http://x/desc.xml", null))
    }

    @Test
    fun `builds m-search message for ssdp discover`() {
        val msg = SsdpDiscovery.buildMSearch("urn:schemas-upnp-org:device:MediaRenderer:1")
        assertTrue(msg.startsWith("M-SEARCH * HTTP/1.1\r\n"))
        assertTrue(msg.contains("HOST: 239.255.255.250:1900\r\n"))
        assertTrue(msg.contains("MAN: \"ssdp:discover\"\r\n"))
        assertTrue(msg.contains("ST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n"))
        assertTrue(msg.endsWith("\r\n\r\n"))
    }

    @Test
    fun `parses ssdp headers case-insensitively`() {
        val headers = SsdpDiscovery.parseHeaders("HTTP/1.1 200 OK\r\nLocation: http://192.168.18.239:9197/dmr/description.xml\r\nST: upnp:rootdevice\r\nUSN: uuid:x::upnp:rootdevice\r\n\r\n")
        assertEquals("http://192.168.18.239:9197/dmr/description.xml", headers["location"])
        assertEquals("upnp:rootdevice", headers["st"])
        assertEquals("uuid:x::upnp:rootdevice", headers["usn"])
    }

    @Test
    fun `parseRange handles normal and suffix ranges`() {
        assertEquals(MediaHttpServer.RangeSpec(0, 99), MediaHttpServer.parseRange("bytes=0-99", 1000))
        assertEquals(MediaHttpServer.RangeSpec(500, 999), MediaHttpServer.parseRange("bytes=500-", 1000))
        assertEquals(MediaHttpServer.RangeSpec(900, 999), MediaHttpServer.parseRange("bytes=-100", 1000))
        assertEquals(MediaHttpServer.RangeSpec(0, 999), MediaHttpServer.parseRange("bytes=0-5000", 1000))
        assertNull(MediaHttpServer.parseRange("bytes=1000-1200", 1000))
        assertNull(MediaHttpServer.parseRange("bytes=500-100", 1000))
        assertNull(MediaHttpServer.parseRange("items=0-10", 1000))
        assertNull(MediaHttpServer.parseRange(null, 1000))
    }

    @Test
    fun `mime type mapping covers common media and falls back`() {
        assertEquals("video/mp4", MediaHttpServer.mimeTypeFor("filme.MP4"))
        assertEquals("video/x-matroska", MediaHttpServer.mimeTypeFor("filme.mkv"))
        assertEquals("audio/mpeg", MediaHttpServer.mimeTypeFor("musica.mp3"))
        assertEquals("application/octet-stream", MediaHttpServer.mimeTypeFor("arquivo.xyz"))
        assertTrue(MediaHttpServer.isVideoMime("video/mp4"))
        assertFalse(MediaHttpServer.isVideoMime("audio/mpeg"))
    }

    @Test
    fun `didl metadata escapes title and url and picks upnp class`() {
        val video = DlnaClient.buildDidlMetadata("A & B <teste>", "http://192.168.18.5:8765/a%20b.mp4", "video/mp4", isVideo = true)
        assertTrue(video.contains("object.item.videoItem"))
        assertTrue(video.contains("A &amp; B &lt;teste&gt;"))
        assertTrue(video.contains("http-get:*:video/mp4:DLNA.ORG_OP=01;DLNA.ORG_CI=0"))
        val audio = DlnaClient.buildDidlMetadata("track", "http://x/y.mp3", "audio/mpeg", isVideo = false)
        assertTrue(audio.contains("object.item.audioItem.musicTrack"))
    }

    @Test
    fun `soap envelope contains service action and escaped args`() {
        val xml = DlnaClient.buildEnvelope(
            DlnaClient.AV_TRANSPORT,
            "SetAVTransportURI",
            listOf("InstanceID" to "0", "CurrentURI" to "http://192.168.18.5:8765/a&b.mp4")
        )
        assertTrue(xml.contains("<u:SetAVTransportURI xmlns:u=\"${DlnaClient.AV_TRANSPORT}\">"))
        assertTrue(xml.contains("<CurrentURI>http://192.168.18.5:8765/a&amp;b.mp4</CurrentURI>"))
    }

    @Test
    fun `extractTag finds tags with or without namespace`() {
        assertEquals("PLAYING", DlnaClient.extractTag("<CurrentTransportState>PLAYING</CurrentTransportState>", "CurrentTransportState"))
        assertEquals("42", DlnaClient.extractTag("<u:CurrentVolume>42</u:CurrentVolume>", "CurrentVolume"))
        assertNull(DlnaClient.extractTag("<Other>x</Other>", "CurrentVolume"))
    }

    @Test
    fun `clock parsing and formatting round trip`() {
        assertEquals(3723, DlnaClient.parseClock("01:02:03"))
        assertEquals(3723, DlnaClient.parseClock("01:02:03.500"))
        assertNull(DlnaClient.parseClock("1:2"))
        assertNull(DlnaClient.parseClock(null))
        assertEquals("01:02:03", DlnaClient.formatClock(3723))
        assertEquals("00:00:00", DlnaClient.formatClock(-1))
    }

    @Test
    fun `endpoints prefer discovered control urls over template`() {
        val discovered = TvDevice(
            udn = "uuid:1", name = "TV", model = "", manufacturer = "", ip = "192.168.18.239",
            avTransportControlUrl = "http://192.168.18.239:9197/upnp/control/AVTransport1",
            renderingControlUrl = "http://192.168.18.239:9197/upnp/control/RenderingControl1"
        )
        val e1 = DlnaClient.endpointsFor(discovered, "http://%s:9197/dmr/control/")
        assertEquals("http://192.168.18.239:9197/upnp/control/AVTransport1", e1.avTransport)
        assertEquals("http://192.168.18.239:9197/upnp/control/RenderingControl1", e1.renderingControl)

        val manual = TvDevice.manual("192.168.18.239")
        val e2 = DlnaClient.endpointsFor(manual, "http://%s:9197/dmr/control/")
        assertEquals("http://192.168.18.239:9197/dmr/control/AVTransport", e2.avTransport)
        assertEquals("http://192.168.18.239:9197/dmr/control/RenderingControl", e2.renderingControl)
    }
}
