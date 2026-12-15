package com.zenvyra.app.data.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionRedirectPolicyTest {
    @Test
    fun blocksHttpsToHttp() {
        assertFalse(SubscriptionRedirectPolicy.allowRedirect(priorIsHttps = true, nextIsHttps = false))
    }

    @Test
    fun allowsHttpsToHttps() {
        assertTrue(SubscriptionRedirectPolicy.allowRedirect(priorIsHttps = true, nextIsHttps = true))
    }

    @Test
    fun allowsHttpToHttp() {
        assertTrue(SubscriptionRedirectPolicy.allowRedirect(priorIsHttps = false, nextIsHttps = false))
    }

    @Test
    fun stripsAuthorizationOnHostChange() {
        assertTrue(SubscriptionRedirectPolicy.shouldStripHeaderOnHostChange("Authorization"))
        assertTrue(SubscriptionRedirectPolicy.shouldStripHeaderOnHostChange("X-Api-Key"))
        assertFalse(SubscriptionRedirectPolicy.shouldStripHeaderOnHostChange("User-Agent"))
        assertFalse(SubscriptionRedirectPolicy.shouldStripHeaderOnHostChange("Accept"))
    }
}
