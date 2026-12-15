package com.zenvyra.app.data.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HeaderTextTest {
    @Test
    fun parses_line_headers() {
        val map = HeaderText.parse("User-Agent: TestAgent\nX-HWID: abc123")
        assertEquals("TestAgent", map["User-Agent"])
        assertEquals("abc123", map["X-HWID"])
    }

    @Test
    fun parseForFetch_expands_hwid_placeholder_without_context() {
        val map = HeaderText.parseForFetch("X-HWID: {hwid}", context = null)
        assertEquals("unknown", map["X-HWID"])
    }

    @Test
    fun parseForFetch_can_ensure_user_agent() {
        val map = HeaderText.parseForFetch("", context = null, ensureDefaults = true)
        assertTrue(map.keys.any { it.equals("User-Agent", ignoreCase = true) })
    }
}
