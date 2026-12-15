package com.zenvyra.app.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiFormatSubscriptionParserTest {
    private val parser = SubscriptionParser()

    @Test
    fun sip008_json_parses_shadowsocks_servers() {
        val body = """
            {"version":1,"servers":[
              {"server":"1.2.3.4","server_port":8388,"method":"aes-256-gcm","password":"secret","remarks":"SIP008 Node"}
            ]}
        """.trimIndent()
        val result = parser.parse(body, "sub-sip")
        assertEquals(1, result.profiles.size)
        assertEquals("1.2.3.4", result.profiles[0].server)
        assertEquals(8388, result.profiles[0].port)
    }

    @Test
    fun clash_yaml_parses_ss_proxy() {
        val body = """
            proxies:
              - name: Clash SS
                type: ss
                server: 10.0.0.1
                port: 443
                cipher: aes-128-gcm
                password: pass
        """.trimIndent()
        val result = parser.parse(body, "sub-clash")
        assertEquals(1, result.profiles.size)
        assertEquals("10.0.0.1", result.profiles[0].server)
        assertTrue(result.profiles[0].rawLink.startsWith("ss://"))
    }

    @Test
    fun xray_outbound_json_parses_vless() {
        val body = """
            {
              "protocol": "vless",
              "tag": "xray-vless",
              "settings": {
                "vnext": [{
                  "address": "example.com",
                  "port": 443,
                  "users": [{"id": "11111111-1111-1111-1111-111111111111", "encryption": "none"}]
                }]
              },
              "streamSettings": {"network": "tcp", "security": "tls", "tlsSettings": {"serverName": "example.com"}}
            }
        """.trimIndent()
        val result = parser.parse(body, "sub-xray")
        assertEquals(1, result.profiles.size)
        assertEquals("example.com", result.profiles[0].server)
        assertTrue(result.profiles[0].rawLink.startsWith("vless://"))
    }
}
