package com.zenvyra.app.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class VpnSettingsTest {
    @Test
    fun networkProtectionDefaultsAreEnabled() {
        val settings = VpnSettings()
        assertEquals(true, settings.killSwitch)
        assertEquals(true, settings.ipv6Enabled)
        assertEquals(DnsMode.DOH, settings.dnsMode)
    }

    @Test
    fun savedDotModeIsUpgradedToDoh() {
        val settings = VpnSettings(dnsMode = DnsMode.DOT, dns = "tls://1.1.1.1").normalized()
        assertEquals(DnsMode.DOH, settings.dnsMode)
        assertEquals("1.1.1.1", settings.dns)
    }

    @Test
    fun blankDnsGetsTheModeDefault() {
        assertEquals("https://1.1.1.1/dns-query", VpnSettings(dnsMode = DnsMode.DOH, dns = " ").normalized().dns)
        // Default mode is DoH so a blank DNS uses the encrypted default, not plain 1.1.1.1.
        assertEquals("https://1.1.1.1/dns-query", VpnSettings(dns = "").normalized().dns)
        assertEquals("1.1.1.1", VpnSettings(dnsMode = DnsMode.PLAIN, dns = "").normalized().dns)
    }
}
