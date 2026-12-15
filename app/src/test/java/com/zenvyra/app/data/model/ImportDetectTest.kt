package com.zenvyra.app.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportDetectTest {
    @Test
    fun subscriptionUrlIsDetected() {
        val detected = ImportRequests.detect("  https://example.com/sub?token=abc  ")
        assertTrue(detected is DetectedImport.SubscriptionUrl)
        assertEquals("https://example.com/sub?token=abc", (detected as DetectedImport.SubscriptionUrl).url)
    }

    @Test
    fun singleAndMultipleServerLinksAreDetected() {
        val one = ImportRequests.detect("vless://uuid@host:443?security=tls#node")
        assertEquals(1, (one as DetectedImport.Links).links.size)

        val many = ImportRequests.detect(
            "trojan://pass@a.example.com:443#a\nhysteria2://pw@b.example.com:443#b\ntrojan://pass@a.example.com:443#a"
        )
        // The duplicate line is collapsed.
        assertEquals(2, (many as DetectedImport.Links).links.size)
    }

    @Test
    fun unrelatedTextIsNotAnImport() {
        assertTrue(ImportRequests.detect("") is DetectedImport.Unknown)
        assertTrue(ImportRequests.detect("hello world") is DetectedImport.Unknown)
        assertTrue(ImportRequests.detect("ftp://example.com") is DetectedImport.Unknown)
    }
}
