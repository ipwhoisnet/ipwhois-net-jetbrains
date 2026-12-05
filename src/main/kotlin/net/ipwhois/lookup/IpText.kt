package net.ipwhois.lookup

import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** Finding and checking IP addresses in text. No IDE classes here, so it can be tested on its own. */
object IpText {
    private const val OCTET = "(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)"
    private val IPV4_STRICT = Regex("^$OCTET(?:\\.$OCTET){3}$")
    private val CANDIDATE = Regex(
        "(?<![0-9A-Za-z.:])(?:$OCTET(?:\\.$OCTET){3}|(?:[0-9A-Fa-f]{0,4}:){2,7}[0-9A-Fa-f]{0,4}(?:%[0-9A-Za-z]+)?)(?![0-9A-Za-z.:])"
    )
    private val HOST = Regex("^([a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z0-9-]{2,63}$")

    fun isIpv4(s: String): Boolean = IPV4_STRICT.matches(s)

    /** Parses an IPv6 literal without any DNS. Returns the 8 groups or null. */
    fun ipv6Groups(s: String): IntArray? {
        var x = s.lowercase()
        if (x.isEmpty() || !x.all { it.isDigit() || it in 'a'..'f' || it == ':' || it == '.' }) return null
        var tail = IntArray(0)
        val lastColon = x.lastIndexOf(':')
        if (x.indexOf('.') >= 0) {
            val v4 = x.substring(lastColon + 1)
            if (!isIpv4(v4)) return null
            val o = v4.split('.').map { it.toInt() }
            tail = intArrayOf(o[0] * 256 + o[1], o[2] * 256 + o[3])
            x = x.substring(0, lastColon + 1) + "0:0"
        }
        val parts = x.split("::")
        if (parts.size > 2) return null
        fun groups(p: String): List<Int>? {
            if (p.isEmpty()) return emptyList()
            return p.split(':').map { g -> if (g.isEmpty() || g.length > 4) return null else g.toInt(16) }
        }
        val head = groups(parts[0]) ?: return null
        val back = if (parts.size == 2) groups(parts[1]) ?: return null else emptyList()
        val all: List<Int> = if (parts.size == 2) {
            val fill = 8 - head.size - back.size
            if (fill < 1) return null
            head + List(fill) { 0 } + back
        } else head
        if (all.size != 8) return null
        val out = all.toIntArray()
        if (tail.isNotEmpty()) { out[6] = tail[0]; out[7] = tail[1] }
        return out
    }

    fun isIp(s: String): Boolean = isIpv4(s) || ipv6Groups(s) != null

    private val V4_PRIVATE = listOf(
        "0.0.0.0" to 8, "10.0.0.0" to 8, "100.64.0.0" to 10, "127.0.0.0" to 8,
        "169.254.0.0" to 16, "172.16.0.0" to 12, "192.0.0.0" to 24, "192.0.2.0" to 24,
        "192.168.0.0" to 16, "198.18.0.0" to 15, "198.51.100.0" to 24, "203.0.113.0" to 24,
        "224.0.0.0" to 3,
    ).map { (base, bits) -> v4ToLong(base) to bits }

    private fun v4ToLong(ip: String): Long = ip.split('.').fold(0L) { n, o -> n * 256 + o.toLong() }

    /** True for addresses that mean something on the public internet. Private and reserved ones are never sent. */
    fun isPublic(ip: String): Boolean {
        if (isIpv4(ip)) {
            val n = v4ToLong(ip)
            return V4_PRIVATE.none { (base, bits) -> (n shr (32 - bits)) == (base shr (32 - bits)) }
        }
        val g = ipv6Groups(ip) ?: return false
        if (g.all { it == 0 }) return false
        if (g.take(7).all { it == 0 } && g[7] == 1) return false
        val first = g[0]
        if (first and 0xfe00 == 0xfc00) return false          // unique local
        if (first and 0xffc0 == 0xfe80) return false          // link-local
        if (first and 0xff00 == 0xff00) return false          // multicast
        if (first == 0x2001 && g[1] == 0x0db8) return false   // documentation
        return first and 0xe000 == 0x2000                     // global unicast is 2000::/3
    }

    /** The IP address in [line] that covers [column], or null. */
    fun ipAt(line: String, column: Int): String? {
        for (m in CANDIDATE.findAll(line)) {
            if (column < m.range.first || column > m.range.last + 1) continue
            val ip = m.value.substringBefore('%')
            return if (isIp(ip)) ip else null
        }
        return null
    }

    /** Accepts an IP, a hostname or a URL. Returns the bare host, or "" when it is none of these. */
    fun cleanQuery(input: String?): String {
        var q = (input ?: "").trim().lowercase()
        if (Regex("^[a-z][a-z0-9+.-]*://").containsMatchIn(q)) {
            q = try { URI(q).host ?: "" } catch (e: Exception) { "" }
        }
        q = q.removePrefix("[").removeSuffix("]")
        if (isIp(q)) return q
        q = q.replace(Regex(":\\d{1,5}$"), "").removeSuffix(".")
        return if (q.length <= 253 && HOST.matches(q)) q else ""
    }

    fun reportUrl(q: String): String = when {
        isIpv4(q) -> "https://ipwhois.net/ipv4/$q"
        ipv6Groups(q) != null -> "https://ipwhois.net/ipv6/${q.lowercase()}"
        else -> "https://ipwhois.net/domain/" + URLEncoder.encode(q, StandardCharsets.UTF_8)
    }
}
