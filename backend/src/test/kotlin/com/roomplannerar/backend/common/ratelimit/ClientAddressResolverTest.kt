package com.roomplannerar.backend.common.ratelimit

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ClientAddressResolverTest {
    private val trusting = ClientAddressResolver(listOf("10.0.0.0/8", "192.168.1.5", "fd00::/8"))
    private val strict = ClientAddressResolver(emptyList())

    @Test
    fun `app-launch (non-functional) - rate limit - X-Forwarded-For is ignored when the peer is not a trusted proxy`() {
        strict.resolveKey("203.0.113.7", listOf("198.51.100.1")) shouldBe "203.0.113.7"
        trusting.resolveKey("203.0.113.7", listOf("198.51.100.1")) shouldBe "203.0.113.7"
    }

    @Test
    fun `app-launch (non-functional) - rate limit - X-Forwarded-For from a trusted proxy yields the first untrusted address`() {
        trusting.resolveKey("10.1.2.3", listOf("198.51.100.1")) shouldBe "198.51.100.1"
        trusting.resolveKey("10.1.2.3", listOf("6.6.6.6, 198.51.100.1, 10.9.9.9")) shouldBe "198.51.100.1"
        trusting.resolveKey("192.168.1.5", listOf("6.6.6.6", "198.51.100.2")) shouldBe "198.51.100.2"
    }

    @Test
    fun `app-launch (non-functional) - rate limit - a trusted proxy without the header or with only proxies falls back safely`() {
        trusting.resolveKey("10.1.2.3", emptyList()) shouldBe "10.1.2.3"
        trusting.resolveKey("10.1.2.3", listOf("10.2.2.2, 10.3.3.3")) shouldBe "10.2.2.2"
    }

    @Test
    fun `app-launch (non-functional) - rate limit - a malformed entry stops at the nearest known hop`() {
        trusting.resolveKey("10.1.2.3", listOf("1.1.1.1, not-an-ip")) shouldBe "10.1.2.3"
        trusting.resolveKey("10.1.2.3", listOf("1.1.1.1, evil.example.com")) shouldBe "10.1.2.3"
        trusting.resolveKey("10.1.2.3", listOf("1.1.1.1, junk, 10.4.4.4")) shouldBe "10.4.4.4"
    }

    @Test
    fun `app-launch (non-functional) - rate limit - IPv6 clients share a key per 64-bit prefix`() {
        val a = strict.resolveKey("2001:db8:1:2:aaaa::1", emptyList())
        val b = strict.resolveKey("2001:db8:1:2:bbbb::9", emptyList())
        val other = strict.resolveKey("2001:db8:1:3::1", emptyList())

        a shouldBe b
        (a == other) shouldBe false
    }

    @Test
    fun `app-launch (non-functional) - rate limit - bracketed IPv6 and IPv4-mapped forwarded entries are understood`() {
        trusting.resolveKey("fd00::1", listOf("[2001:db8::5]")) shouldBe strict.resolveKey("2001:db8::5", emptyList())
        trusting.resolveKey("10.0.0.1", listOf("::ffff:198.51.100.3")) shouldBe "198.51.100.3"
    }

    @Test
    fun `app-launch (non-functional) - rate limit - an unparsable peer address is still bounded as a key`() {
        strict.resolveKey("weird".repeat(30), emptyList()).length shouldBe 64
        strict.resolveKey(null, emptyList()) shouldBe ""
    }

    @Test
    fun `app-launch (non-functional) - rate limit - invalid trusted proxy settings are rejected at startup`() {
        shouldThrow<IllegalArgumentException> { ClientAddressResolver(listOf("proxy.local")) }
        shouldThrow<IllegalArgumentException> { ClientAddressResolver(listOf("10.0.0.0/33")) }
        shouldThrow<IllegalArgumentException> { ClientAddressResolver(listOf("10.0.0.0/x")) }
    }

    @Test
    fun `app-launch (non-functional) - rate limit - CIDR prefixes that are not byte aligned match correctly`() {
        val resolver = ClientAddressResolver(listOf("172.16.0.0/12"))

        resolver.resolveKey("172.31.255.255", listOf("1.2.3.4")) shouldBe "1.2.3.4"
        resolver.resolveKey("172.32.0.1", listOf("1.2.3.4")) shouldBe "172.32.0.1"
    }

    @Test
    fun `app-launch (non-functional) - rate limit - out-of-range IPv4 octets are not addresses and cannot reach DNS`() {
        listOf("999.1.1.1", "1.1.1.256", "256.256.256.256", "1.2.3", "1.2.3.4.5", "01a.2.3.4", "1..2.3", "-1.2.3.4", "1.2.3.4 ").forEach {
            ClientAddressResolver.parseLiteral(it).let { parsed -> (parsed == null || it.trim() == "1.2.3.4") shouldBe true }
        }
        ClientAddressResolver.parseLiteral("999.1.1.1") shouldBe null
        ClientAddressResolver.parseLiteral("1.2.3.4")!!.hostAddress shouldBe "1.2.3.4"
        ClientAddressResolver.parseLiteral("0.0.0.0")!!.hostAddress shouldBe "0.0.0.0"
        ClientAddressResolver.parseLiteral("255.255.255.255")!!.hostAddress shouldBe "255.255.255.255"
        trusting.resolveKey("10.1.2.3", listOf("999.1.1.1")) shouldBe "10.1.2.3"
    }

    @Test
    fun `app-launch (non-functional) - rate limit - malformed IPv6 literals and hostnames are rejected without resolving`() {
        listOf("::1%eth0", "fe80::1%1", "1::2::3", ":::", "1:2:3:4:5:6:7:8:9", "::ffff:999.1.1.1", "g::1", "example.com", "localhost", "")
            .forEach { ClientAddressResolver.parseLiteral(it) shouldBe null }
        // JDK sends a string to DNS unless it starts with a hex digit or a colon.
        listOf(".:1", "..:", ".::1").forEach { ClientAddressResolver.IPV6.matches(it) shouldBe false }
        ClientAddressResolver.parseLiteral("::")!!.hostAddress shouldBe "0:0:0:0:0:0:0:0"
        ClientAddressResolver.parseLiteral("2001:db8::1")!!.address.size shouldBe 16
    }

    @Test
    fun `app-launch (non-functional) - rate limit - only the last 10 forwarded hops are examined`() {
        val chain = (1..30).joinToString(", ") { "10.0.0.$it" }

        trusting.resolveKey("10.1.2.3", listOf("6.6.6.6, $chain")) shouldBe "10.0.0.21"
    }
}
