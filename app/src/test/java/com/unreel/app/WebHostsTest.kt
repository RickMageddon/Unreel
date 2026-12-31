package com.unreel.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebHostsTest {
    @Test
    fun `the sites and their sign-in pages stay inside`() {
        for (host in listOf("www.instagram.com", "m.youtube.com", "youtu.be", "accounts.google.com", "M.Facebook.com")) {
            assertTrue(host, WebHosts.staysInside("https", host))
        }
    }

    @Test
    fun `everything else leaves`() {
        for (host in listOf("example.com", "notinstagram.com", "instagram.com.evil.com", "accounts.google.evil.com", null)) {
            assertFalse("$host", WebHosts.staysInside("https", host))
        }
        assertFalse(WebHosts.staysInside("http", "www.instagram.com"))
        assertFalse(WebHosts.staysInside("intent", "www.instagram.com"))
    }
}
