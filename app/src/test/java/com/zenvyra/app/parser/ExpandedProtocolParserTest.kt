package com.zenvyra.app.parser

import com.zenvyra.app.data.model.ProxyProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpandedProtocolParserTest {
    private val parser = ShareLinkParser()

    @Test
    fun socks5_link_parses() {
        val p = parser.parse("socks5://user:pass@10.0.0.1:1080#Home", "m")
        assertNotNull(p)
        assertEquals(ProxyProtocol.SOCKS, p!!.protocol)
        assertEquals("10.0.0.1", p.server)
        assertEquals(1080, p.port)
        assertEquals("user", p.username)
        assertEquals("pass", p.password)
    }

    @Test
    fun http_proxy_link_parses() {
        val p = parser.parse("http://alice:secret@proxy.example:8080#Corp", "m")
        assertNotNull(p)
        assertEquals(ProxyProtocol.HTTP, p!!.protocol)
        assertEquals("proxy.example", p.server)
        assertEquals(8080, p.port)
    }

    @Test
    fun wireguard_link_parses() {
        val p = parser.parse(
            "wireguard://SECRETKEY@engage.cloudflareclient.com:2408?publickey=PEERPUB&address=172.16.0.2/32&mtu=1280#WARP",
            "m"
        )
        assertNotNull(p)
        assertEquals(ProxyProtocol.WIREGUARD, p!!.protocol)
        assertEquals("SECRETKEY", p.password)
        assertEquals("PEERPUB", p.publicKey)
        assertEquals(1280, p.wgMtu)
    }

    @Test
    fun vless_xhttp_mode_and_spx_preserved() {
        val link = "vless://11111111-1111-1111-1111-111111111111@example.com:443" +
            "?type=xhttp&security=reality&pbk=abc&sid=def&spx=%2F&mode=stream-up&sni=example.com#x"
        val p = parser.parse(link, "m")
        assertNotNull(p)
        assertEquals("xhttp", p!!.network)
        assertEquals("stream-up", p.xhttpMode)
        assertEquals("/", p.spiderX)
        assertEquals("reality", p.security)
    }
}
