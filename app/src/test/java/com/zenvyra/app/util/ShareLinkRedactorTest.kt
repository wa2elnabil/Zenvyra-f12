package com.zenvyra.app.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareLinkRedactorTest {
    @Test
    fun redactsShareLinks() {
        val raw = "connect vless://uuid@host:443?security=tls#Name and ss://abc@1.2.3.4:8388#SS"
        val out = ShareLinkRedactor.redact(raw)
        assertTrue(out.contains("vless://[redacted]"))
        assertTrue(out.contains("ss://[redacted]"))
        assertFalse(out.contains("uuid@"))
        assertFalse(out.contains("1.2.3.4"))
    }
}
