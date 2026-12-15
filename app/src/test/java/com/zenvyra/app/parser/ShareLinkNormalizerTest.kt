package com.zenvyra.app.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareLinkNormalizerTest {
    private val parser = ShareLinkParser()

    @Test
    fun lowercasesSchemeAndTrims() {
        val n = ShareLinkNormalizer.forParse("  VLESS://uuid@example.com:443?security=tls#X  ")
        assertNotNull(n)
        assertTrue(n!!.startsWith("vless://"))
    }

    @Test
    fun stripsBomAndZeroWidth() {
        val n = ShareLinkNormalizer.forParse("\uFEFFvless://uuid@example.com:443?security=tls#Z")
        assertNotNull(n)
        assertTrue(n!!.startsWith("vless://"))
    }

    @Test
    fun compactsVmessBase64Whitespace() {
        val body = "eyJ2IjoiMiIsInBzIjoiQSIsImFkZCI6ImV4YW1wbGUuY29tIiwicG9ydCI6IjQ0MyIsImlkIjoi"
        val spaced = body.chunked(8).joinToString(" ")
        val n = ShareLinkNormalizer.forParse("vmess://$spaced#Name")
        assertNotNull(n)
        assertTrue(!n!!.substringAfter("vmess://").substringBefore('#').contains(' '))
    }

    @Test
    fun rejectsMultiLinkPaste() {
        val multi = """
            vless://a@one.example:443?security=tls#One
            vless://b@two.example:443?security=tls#Two
        """.trimIndent()
        assertNull(ShareLinkNormalizer.forParse(multi))
    }

    @Test
    fun parserAcceptsAmpEntityInQuery() {
        val link = "vless://11111111-1111-1111-1111-111111111111@example.com:443?security=tls&amp;type=ws&path=%2Fws#Q"
        val profile = parser.parse(link, "sub")
        assertNotNull(profile)
        assertEquals("ws", profile!!.network)
        assertEquals("/ws", profile.path)
    }
}
