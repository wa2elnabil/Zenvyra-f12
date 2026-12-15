package com.zenvyra.app.core

import com.zenvyra.app.data.model.VpnSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Tun2SocksConfigTest {
    private val tunnel = Tun2Socks(File("."))

    @Test
    fun ipv6EnabledForwardsInsideTunnel() {
        val config = tunnel.buildConfig(1080, VpnSettings(ipv6Enabled = true))
        assertTrue(config.contains("ipv6: 'fc00::2'"))
    }

    @Test
    fun ipv6DisabledOmitsForwardingAddressSoCapturedPacketsAreDropped() {
        val config = tunnel.buildConfig(1080, VpnSettings(ipv6Enabled = false))
        assertFalse(config.contains("ipv6:"))
    }
}
