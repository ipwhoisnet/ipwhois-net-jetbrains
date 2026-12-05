package net.ipwhois.lookup

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IpTextTest {
    @Test
    fun findsIpUnderCursor() {
        val line = "Dec  5 10:01:02 sshd[811]: Failed password for root from 185.220.101.4 port 52144"
        val col = line.indexOf("185.220") + 5
        assertEquals("185.220.101.4", IpText.ipAt(line, col))
        assertNull(IpText.ipAt(line, 3))
        val v6 = "client 2a00:1450:4001:82a::200e connected"
        assertEquals("2a00:1450:4001:82a::200e", IpText.ipAt(v6, 12))
        assertNull(IpText.ipAt("version 1.2.3.4.5 here", 10))
        assertNull(IpText.ipAt("time 10:01:02 here", 7))
    }

    @Test
    fun publicAndPrivate() {
        listOf("8.8.8.8", "1.1.1.1", "2a00:1450:4001:82a::200e", "2606:4700::1111").forEach { assertTrue(it, IpText.isPublic(it)) }
        listOf("10.1.2.3", "192.168.1.1", "127.0.0.1", "100.64.0.1", "172.20.0.1", "224.0.0.1", "::1", "::",
            "fe80::1", "fd00::5", "2001:db8::1", "ff02::1").forEach { assertFalse(it, IpText.isPublic(it)) }
    }

    @Test
    fun ipv6Parsing() {
        assertTrue(IpText.isIp("::ffff:8.8.8.8"))
        assertFalse(IpText.isIp("1::2::3"))
        assertFalse(IpText.isIp("12345::1"))
        assertFalse(IpText.isIp("a:b:c"))
        assertTrue(IpText.isIp("1:2:3:4:5:6:7:8"))
    }

    @Test
    fun cleansQueries() {
        assertEquals("example.com", IpText.cleanQuery(" https://Example.com/path?x=1 "))
        assertEquals("8.8.8.8", IpText.cleanQuery("8.8.8.8"))
        assertEquals("2a00:1450::1", IpText.cleanQuery("[2a00:1450::1]"))
        assertEquals("example.com", IpText.cleanQuery("example.com:8080"))
        assertEquals("", IpText.cleanQuery("not a host"))
        assertEquals("https://ipwhois.net/ipv4/8.8.8.8", IpText.reportUrl("8.8.8.8"))
        assertEquals("https://ipwhois.net/domain/example.com", IpText.reportUrl("example.com"))
    }

    @Test
    fun readsApiAnswer() {
        val host = JsonParser.parseString(
            """{"query":"dns.google","kind":"domain","report_url":"https://ipwhois.net/ipv4/8.8.8.8",
               "server":{"ip":"8.8.8.8","asn":15169,"isp":"Google","organization":"Google LLC","city":"Mountain View",
               "region":"California","country":"United States","type":"hosting"},"blacklist":{"listed":false}}"""
        ).asJsonObject
        val r = LookupClient.toResult("dns.google", host)
        assertEquals("dns.google → 8.8.8.8", r.title)
        assertEquals(
            listOf("Google · AS15169", "Google LLC", "Mountain View, California, United States", "Hosting network", "Not blacklisted"),
            r.lines,
        )
    }
}
