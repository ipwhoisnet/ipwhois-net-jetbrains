package net.ipwhois.lookup

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap

class LookupException(message: String) : Exception(message)

/** What one lookup returned, already reduced to the lines we show. */
data class LookupResult(
    val query: String,
    val ip: String?,
    val lines: List<String>,
    val reportUrl: String,
) {
    val title: String get() = if (ip != null && ip != query) "$query → $ip" else query
}

object LookupClient {
    const val ENDPOINT = "https://ipwhois.net/api/ext/v1/lookup.php"
    private const val CACHE_MS = 24L * 3600 * 1000
    private const val CACHE_MAX = 500

    private val http: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .followRedirects(HttpClient.Redirect.NEVER)
        .build()
    private val cache = ConcurrentHashMap<String, Pair<Long, LookupResult>>()

    fun cached(query: String): LookupResult? {
        val hit = cache[query] ?: return null
        return if (System.currentTimeMillis() - hit.first < CACHE_MS) hit.second else null
    }

    /** One request to ipwhois.net. Blocks, so never call it on the UI thread. */
    fun lookup(query: String, apiKey: String, version: String): LookupResult {
        cached(query)?.let { return it }
        val req = HttpRequest.newBuilder(URI(ENDPOINT))
            .timeout(Duration.ofSeconds(6))
            .header("X-Lookup-Host", query)
            .header("User-Agent", "IPWHOIS.net JetBrains plugin/$version")
            .header("Accept", "application/json")
            .apply { if (apiKey.isNotBlank()) header("X-API-Key", apiKey.trim()) }
            .GET()
            .build()
        val res = try {
            http.send(req, HttpResponse.BodyHandlers.ofString())
        } catch (e: java.net.http.HttpTimeoutException) {
            throw LookupException("The lookup timed out.")
        } catch (e: Exception) {
            throw LookupException("Could not reach ipwhois.net.")
        }
        val body = try { JsonParser.parseString(res.body()).asJsonObject } catch (e: Exception) { null }
        if (res.statusCode() == 429) {
            throw LookupException("The free daily lookups are used up. They reset tomorrow, or add an API key in Settings | Tools | IPWHOIS.net.")
        }
        val host = body?.obj("host")
        if (res.statusCode() != 200 || body == null || body.bool("success") != true || host == null) {
            throw LookupException(body?.obj("error")?.str("message") ?: "The lookup service did not answer.")
        }
        host.obj("error")?.str("message")?.let { throw LookupException(it) }
        val result = toResult(query, host)
        if (cache.size >= CACHE_MAX) cache.keys.firstOrNull()?.let { cache.remove(it) }
        cache[query] = System.currentTimeMillis() to result
        return result
    }

    fun toResult(query: String, host: JsonObject): LookupResult {
        val s = host.obj("server") ?: JsonObject()
        val lines = mutableListOf<String>()
        val asn = s.str("asn")?.let { "AS$it" }
        val isp = s.str("isp")
        listOfNotNull(isp, asn).joinToString(" · ").takeIf { it.isNotEmpty() }?.let(lines::add)
        s.str("organization")?.takeIf { it != isp }?.let(lines::add)
        listOfNotNull(s.str("city"), s.str("region"), s.str("country")).distinct().joinToString(", ")
            .takeIf { it.isNotEmpty() }?.let(lines::add)
        s.str("type")?.let { lines.add(it.replaceFirstChar(Char::uppercase) + " network") }
        host.obj("blacklist")?.bool("listed")?.let {
            lines.add(if (it) "On the IPWHOIS.net blacklist" else "Not blacklisted")
        }
        if (lines.isEmpty()) lines.add("No data for this address yet.")
        val report = host.str("report_url") ?: s.str("report_url") ?: IpText.reportUrl(query)
        return LookupResult(query, s.str("ip"), lines, report)
    }

    private fun JsonObject.obj(k: String): JsonObject? = get(k)?.takeIf { it.isJsonObject }?.asJsonObject
    private fun JsonObject.str(k: String): String? =
        get(k)?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.takeIf { it.isNotEmpty() }
    private fun JsonObject.bool(k: String): Boolean? =
        get(k)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean
}
