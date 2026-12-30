package com.mohgwatch.core.api

import org.junit.Assert.assertEquals
import org.junit.Test

class ApiHeadersTest {
    @Test fun `every region gets its own host`() {
        assertEquals("https://api-eu2.libreview.io", ApiHeaders.getBaseUrl("EU2"))
        assertEquals("https://api-ca.libreview.io", ApiHeaders.getBaseUrl("ca"))
        assertEquals("https://api.libreview.io", ApiHeaders.getBaseUrl("global"))
    }

    @Test fun `a malformed region never changes the domain`() {
        listOf("", "x.evil.com/", "eu@evil.com", "a b").forEach { assertEquals("https://api.libreview.io", ApiHeaders.getBaseUrl(it)) }
    }
}
